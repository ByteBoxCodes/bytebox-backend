package com.byteboxcodes.byteboxbackend.service.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.json.JSONObject;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.byteboxcodes.byteboxbackend.dto.CreateOrderResponse;
import com.byteboxcodes.byteboxbackend.dto.PaymentStatusResponse;
import com.byteboxcodes.byteboxbackend.dto.VerifyOrderRequest;
import com.byteboxcodes.byteboxbackend.entity.Subscription;
import com.byteboxcodes.byteboxbackend.entity.User;
import com.byteboxcodes.byteboxbackend.repository.SubscriptionRepository;
import com.byteboxcodes.byteboxbackend.repository.UserRepository;
import com.byteboxcodes.byteboxbackend.service.PaymentService;
import com.razorpay.Order;
import com.razorpay.Payment;
import com.razorpay.RazorpayClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {

    private static final String PLAN_LIFETIME = "LIFETIME";

    private final ObjectProvider<RazorpayClient> razorpayClientProvider;
    private final SubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;

    @Value("${razorpay.key.id:}")
    private String razorpayKeyId;

    @Value("${razorpay.key.secret:}")
    private String razorpaySecret;

    @Value("${razorpay.webhook.secret:}")
    private String razorpayWebhookSecret;

    @Value("${razorpay.pro.amount-paise:9900}")
    private int proAmountPaise;

    @Value("${razorpay.pro.currency:INR}")
    private String proCurrency;

    private RazorpayClient requireClient() {
        RazorpayClient client = razorpayClientProvider.getIfAvailable();
        if (client == null || razorpayKeyId.isBlank() || razorpaySecret.isBlank()) {
            throw new IllegalStateException("Razorpay credentials are not configured on the server.");
        }
        return client;
    }

    @Override
    @Transactional
    public CreateOrderResponse createOrder(String email) throws Exception {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));

        reconcilePendingOrderIfPaid(user);

        if (user.isPremium()) {
            throw new IllegalStateException("Your account already has Lifetime PRO access.");
        }

        if (proAmountPaise <= 0) {
            throw new IllegalStateException("Invalid PRO plan amount configured.");
        }

        RazorpayClient client = requireClient();

        String receipt = "pro_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        JSONObject orderRequest = new JSONObject();
        orderRequest.put("amount", proAmountPaise);
        orderRequest.put("currency", proCurrency);
        orderRequest.put("receipt", receipt);
        orderRequest.put("payment_capture", 1);

        JSONObject notes = new JSONObject();
        notes.put("userId", user.getId().toString());
        notes.put("email", user.getEmail());
        notes.put("planType", PLAN_LIFETIME);
        orderRequest.put("notes", notes);

        Order razorpayOrder = client.orders.create(orderRequest);
        String orderId = razorpayOrder.toJson().optString("id", "");
        if (isBlank(orderId)) {
            throw new IllegalStateException("Failed to obtain order ID from Razorpay.");
        }

        LocalDateTime now = LocalDateTime.now();
        Subscription orderRecord = new Subscription();
        orderRecord.setUser(user);
        orderRecord.setRazorpayOrderId(orderId);
        orderRecord.setPlanType(PLAN_LIFETIME);
        orderRecord.setAmountPaise(proAmountPaise);
        orderRecord.setCurrency(proCurrency);
        orderRecord.setStatus("CREATED");
        orderRecord.setCreatedAt(now);
        orderRecord.setStartDate(now);
        orderRecord.setExpiryDate(null);
        orderRecord.setActive(false);

        subscriptionRepository.save(orderRecord);

        return CreateOrderResponse.builder()
                .orderId(orderId)
                .amount(proAmountPaise)
                .currency(proCurrency)
                .keyId(razorpayKeyId.trim())
                .planType(PLAN_LIFETIME)
                .build();
    }

    @Override
    @Transactional
    public PaymentStatusResponse verifyPayment(VerifyOrderRequest req, String email) throws Exception {
        if (req == null
                || isBlank(req.getRazorpayOrderId())
                || isBlank(req.getRazorpayPaymentId())
                || isBlank(req.getRazorpaySignature())) {
            throw new IllegalArgumentException("Missing required Razorpay verification fields.");
        }

        if (isBlank(razorpaySecret)) {
            throw new IllegalStateException("Razorpay secret is not configured.");
        }

        String orderId = req.getRazorpayOrderId().trim();
        String paymentId = req.getRazorpayPaymentId().trim();
        String signature = req.getRazorpaySignature().trim();

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));

        Subscription record = subscriptionRepository.findByRazorpayOrderId(orderId)
                .orElseThrow(() -> new RuntimeException("Payment order not found"));

        if (!record.getUser().getId().equals(user.getId())) {
            throw new SecurityException("This payment order does not belong to the authenticated user.");
        }

        // Idempotency: if already verified/paid (e.g. via webhook or retry), ensure PRO is active and return
        if (record.isActive() && "PAID".equalsIgnoreCase(record.getStatus())) {
            if (!user.isPremium()) {
                user.setPremium(true);
                userRepository.save(user);
            }
            return buildStatusResponse(user);
        }

        // Verify signature against order_id|payment_id
        String payload = orderId + "|" + paymentId;
        String expectedSignature = generateHmacSha256Hex(payload, razorpaySecret.trim());
        if (!constantTimeEquals(expectedSignature, signature.toLowerCase())) {
            throw new SecurityException("Invalid payment signature.");
        }

        // Prevent replay of the same paymentId on a different order
        Optional<Subscription> existingByPayment = subscriptionRepository.findByRazorpayPaymentId(paymentId);
        if (existingByPayment.isPresent() && !existingByPayment.get().getId().equals(record.getId())) {
            throw new SecurityException("Payment ID has already been used for another order.");
        }

        // Confirm payment details directly with Razorpay API using toJson() to avoid Entity.get() generic inference issues
        RazorpayClient client = requireClient();
        Payment payment = client.payments.fetch(paymentId);
        JSONObject paymentJson = payment.toJson();

        String fetchedOrderId = paymentJson.optString("order_id", "");
        int fetchedAmount = paymentJson.optInt("amount", 0);
        String fetchedCurrency = paymentJson.optString("currency", "");
        String fetchedStatus = paymentJson.optString("status", "");

        if (!orderId.equals(fetchedOrderId)) {
            throw new SecurityException("Payment order ID mismatch with Razorpay.");
        }
        int expectedAmount = record.getAmountPaise() != null ? record.getAmountPaise() : proAmountPaise;
        String expectedCurrency = !isBlank(record.getCurrency()) ? record.getCurrency() : proCurrency;
        if (fetchedAmount != expectedAmount || !expectedCurrency.equalsIgnoreCase(fetchedCurrency)) {
            throw new SecurityException("Payment amount or currency mismatch.");
        }
        if (!"captured".equalsIgnoreCase(fetchedStatus) && !"authorized".equalsIgnoreCase(fetchedStatus)) {
            throw new RuntimeException("Payment is not captured yet (status: " + fetchedStatus + ").");
        }

        activateLifetimeMembership(record, user, paymentId, "CHECKOUT");
        return buildStatusResponse(user);
    }

    @Override
    @Transactional
    public void handleWebhook(String rawPayload, String signature) throws Exception {
        if (isBlank(razorpayWebhookSecret)) {
            throw new IllegalStateException("RAZORPAY_WEBHOOK_SECRET is not configured.");
        }
        if (isBlank(signature) || isBlank(rawPayload)) {
            throw new SecurityException("Missing webhook signature or payload.");
        }

        String expectedSignature = generateHmacSha256Hex(rawPayload, razorpayWebhookSecret.trim());
        if (!constantTimeEquals(expectedSignature, signature.trim().toLowerCase())) {
            throw new SecurityException("Invalid Razorpay webhook signature.");
        }

        JSONObject event = new JSONObject(rawPayload);
        String eventType = event.optString("event", "");

        if (!"order.paid".equals(eventType)) {
            log.debug("Ignoring Razorpay webhook event: {}", eventType);
            return;
        }

        JSONObject payloadObj = event.optJSONObject("payload");
        if (payloadObj == null) {
            return;
        }

        JSONObject orderWrapper = payloadObj.optJSONObject("order");
        JSONObject orderEntity = orderWrapper != null ? orderWrapper.optJSONObject("entity") : null;
        if (orderEntity == null) {
            return;
        }

        String orderId = orderEntity.optString("id", "");
        String orderStatus = orderEntity.optString("status", "");
        int amountPaid = orderEntity.optInt("amount_paid", 0);
        String currency = orderEntity.optString("currency", "");

        if (orderId.isBlank() || !"paid".equalsIgnoreCase(orderStatus)) {
            return;
        }

        String paymentId = null;
        JSONObject paymentWrapper = payloadObj.optJSONObject("payment");
        JSONObject paymentEntity = paymentWrapper != null ? paymentWrapper.optJSONObject("entity") : null;
        if (paymentEntity != null) {
            paymentId = paymentEntity.optString("id", null);
        }

        Optional<Subscription> recordOpt = subscriptionRepository.findByRazorpayOrderId(orderId);
        if (recordOpt.isEmpty()) {
            log.warn("Webhook order.paid received for unknown orderId={}", orderId);
            return;
        }

        Subscription record = recordOpt.get();
        int expectedAmount = record.getAmountPaise() != null ? record.getAmountPaise() : proAmountPaise;
        String expectedCurrency = !isBlank(record.getCurrency()) ? record.getCurrency() : proCurrency;

        if (amountPaid < expectedAmount || !expectedCurrency.equalsIgnoreCase(currency)) {
            log.warn("Webhook order.paid amount/currency mismatch for orderId={}: paid={} {}", orderId, amountPaid, currency);
            return;
        }

        User user = record.getUser();
        activateLifetimeMembership(record, user, paymentId, "WEBHOOK");
        log.info("Activated LIFETIME PRO via webhook order.paid for user={} orderId={}", user.getEmail(), orderId);
    }

    @Override
    @Transactional
    public PaymentStatusResponse getPaymentStatus(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));
        reconcilePendingOrderIfPaid(user);
        return buildStatusResponse(user);
    }

    private void reconcilePendingOrderIfPaid(User user) {
        if (user.isPremium()) {
            return;
        }
        RazorpayClient client = razorpayClientProvider.getIfAvailable();
        if (client == null || isBlank(razorpayKeyId) || isBlank(razorpaySecret)) {
            return;
        }

        List<Subscription> records = subscriptionRepository.findByUserOrderByStartDateDesc(user);
        Subscription pendingOrder = records.stream()
                .filter(s -> !s.isActive()
                        && "CREATED".equalsIgnoreCase(s.getStatus())
                        && !isBlank(s.getRazorpayOrderId()))
                .findFirst()
                .orElse(null);

        if (pendingOrder == null) {
            return;
        }

        try {
            List<Payment> payments = client.orders.fetchPayments(pendingOrder.getRazorpayOrderId());
            int expectedAmount = pendingOrder.getAmountPaise() != null ? pendingOrder.getAmountPaise() : proAmountPaise;
            String expectedCurrency = !isBlank(pendingOrder.getCurrency()) ? pendingOrder.getCurrency() : proCurrency;

            for (Payment payment : payments) {
                JSONObject json = payment.toJson();
                String status = json.optString("status", "");
                int amount = json.optInt("amount", 0);
                String currency = json.optString("currency", "");
                String paymentId = json.optString("id", "");

                if ("captured".equalsIgnoreCase(status)
                        && amount == expectedAmount
                        && expectedCurrency.equalsIgnoreCase(currency)
                        && !isBlank(paymentId)) {
                    activateLifetimeMembership(pendingOrder, user, paymentId, "RECONCILED");
                    log.info("Reconciled paid Razorpay orderId={} paymentId={} for user={}",
                            pendingOrder.getRazorpayOrderId(), paymentId, user.getEmail());
                    return;
                }
            }
        } catch (Exception ex) {
            log.warn("Unable to reconcile pending Razorpay order {}: {}",
                    pendingOrder.getRazorpayOrderId(), ex.getMessage());
        }
    }

    private void activateLifetimeMembership(Subscription record, User user, String paymentId, String source) {
        LocalDateTime now = LocalDateTime.now();

        if (!isBlank(paymentId) && isBlank(record.getRazorpayPaymentId())) {
            record.setRazorpayPaymentId(paymentId);
        }

        String prevVia = record.getVerifiedVia();
        if (isBlank(prevVia)) {
            record.setVerifiedVia(source);
        } else if (!prevVia.equals(source) && !"BOTH".equals(prevVia)) {
            record.setVerifiedVia("BOTH");
        }

        record.setPlanType(PLAN_LIFETIME);
        record.setStatus("PAID");
        record.setActive(true);
        if (record.getStartDate() == null) {
            record.setStartDate(now);
        }
        record.setExpiryDate(null);
        if (record.getPaidAt() == null) {
            record.setPaidAt(now);
        }

        subscriptionRepository.save(record);

        if (!user.isPremium()) {
            user.setPremium(true);
            userRepository.save(user);
        }
    }

    private PaymentStatusResponse buildStatusResponse(User user) {
        List<Subscription> records = subscriptionRepository.findByUserOrderByStartDateDesc(user);

        Subscription activeLifetime = records.stream()
                .filter(s -> s.isActive() && PLAN_LIFETIME.equalsIgnoreCase(s.getPlanType()))
                .findFirst()
                .orElse(null);

        List<PaymentStatusResponse.PaymentHistoryItem> history = records.stream()
                .map(s -> PaymentStatusResponse.PaymentHistoryItem.builder()
                        .id(s.getId())
                        .orderId(s.getRazorpayOrderId())
                        .paymentId(s.getRazorpayPaymentId())
                        .subscriptionId(s.getRazorpaySubscriptionId())
                        .planType(s.getPlanType() != null ? s.getPlanType()
                                : (s.getRazorpaySubscriptionId() != null ? "MONTHLY_LEGACY" : "UNKNOWN"))
                        .amountPaise(s.getAmountPaise())
                        .currency(s.getCurrency())
                        .status(s.getStatus())
                        .paidAt(s.getPaidAt() != null ? s.getPaidAt().toString()
                                : (s.getStartDate() != null ? s.getStartDate().toString() : null))
                        .expiryDate(s.getExpiryDate() != null ? s.getExpiryDate().toString() : null)
                        .active(s.isActive())
                        .build())
                .toList();

        return PaymentStatusResponse.builder()
                .isPremium(user.isPremium())
                .planType(user.isPremium() ? PLAN_LIFETIME : "FREE")
                .activeOrderId(activeLifetime != null ? activeLifetime.getRazorpayOrderId() : null)
                .activePaymentId(activeLifetime != null ? activeLifetime.getRazorpayPaymentId() : null)
                .paidAt(activeLifetime != null && activeLifetime.getPaidAt() != null
                        ? activeLifetime.getPaidAt().toString()
                        : null)
                .history(history)
                .build();
    }

    private String generateHmacSha256Hex(String data, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        mac.init(key);
        byte[] hash = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder hexString = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) {
                hexString.append('0');
            }
            hexString.append(hex);
        }
        return hexString.toString();
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
