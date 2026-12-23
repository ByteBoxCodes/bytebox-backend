package com.byteboxcodes.byteboxbackend.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import com.byteboxcodes.byteboxbackend.dto.PaymentStatusResponse;
import com.byteboxcodes.byteboxbackend.dto.VerifyOrderRequest;
import com.byteboxcodes.byteboxbackend.entity.Subscription;
import com.byteboxcodes.byteboxbackend.entity.User;
import com.byteboxcodes.byteboxbackend.repository.SubscriptionRepository;
import com.byteboxcodes.byteboxbackend.repository.UserRepository;
import com.razorpay.OrderClient;
import com.razorpay.Payment;
import com.razorpay.PaymentClient;
import com.razorpay.RazorpayClient;

class PaymentServiceImplTest {

    private static final String KEY_ID = "rzp_test_unit_key";
    private static final String KEY_SECRET = "unit_test_secret_123";
    private static final String WEBHOOK_SECRET = "unit_webhook_secret_456";

    private RazorpayClient razorpayClient;
    private PaymentClient paymentClient;
    private OrderClient orderClient;
    private SubscriptionRepository subscriptionRepository;
    private UserRepository userRepository;
    private PaymentServiceImpl paymentService;

    private User user;
    private Subscription createdOrder;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        razorpayClient = mock(RazorpayClient.class);
        paymentClient = mock(PaymentClient.class);
        orderClient = mock(OrderClient.class);
        razorpayClient.payments = paymentClient;
        razorpayClient.orders = orderClient;

        ObjectProvider<RazorpayClient> clientProvider = mock(ObjectProvider.class);
        when(clientProvider.getIfAvailable()).thenReturn(razorpayClient);

        subscriptionRepository = mock(SubscriptionRepository.class);
        userRepository = mock(UserRepository.class);

        paymentService = new PaymentServiceImpl(clientProvider, subscriptionRepository, userRepository);
        ReflectionTestUtils.setField(paymentService, "razorpayKeyId", KEY_ID);
        ReflectionTestUtils.setField(paymentService, "razorpaySecret", KEY_SECRET);
        ReflectionTestUtils.setField(paymentService, "razorpayWebhookSecret", WEBHOOK_SECRET);
        ReflectionTestUtils.setField(paymentService, "proAmountPaise", 9900);
        ReflectionTestUtils.setField(paymentService, "proCurrency", "INR");

        user = User.builder()
                .id(UUID.randomUUID())
                .email("buyer@example.com")
                .username("buyer")
                .name("Buyer")
                .role("USER")
                .isPremium(false)
                .build();

        createdOrder = new Subscription();
        createdOrder.setId("sub_rec_1");
        createdOrder.setUser(user);
        createdOrder.setRazorpayOrderId("order_123");
        createdOrder.setPlanType("LIFETIME");
        createdOrder.setAmountPaise(9900);
        createdOrder.setCurrency("INR");
        createdOrder.setStatus("CREATED");
        createdOrder.setActive(false);

        when(userRepository.findByEmail("buyer@example.com")).thenReturn(Optional.of(user));
        when(subscriptionRepository.findByRazorpayOrderId("order_123")).thenReturn(Optional.of(createdOrder));
        when(subscriptionRepository.findByUserOrderByStartDateDesc(user)).thenReturn(List.of(createdOrder));
        when(subscriptionRepository.save(any(Subscription.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void verifyPaymentActivatesLifetimeProWithoutClassCastException() throws Exception {
        String paymentId = "pay_999";
        Payment razorpayPayment = new Payment(new JSONObject()
                .put("id", paymentId)
                .put("order_id", "order_123")
                .put("amount", 9900)
                .put("currency", "INR")
                .put("status", "captured"));

        when(paymentClient.fetch(paymentId)).thenReturn(razorpayPayment);
        when(subscriptionRepository.findByRazorpayPaymentId(paymentId)).thenReturn(Optional.empty());

        VerifyOrderRequest req = new VerifyOrderRequest();
        req.setRazorpayOrderId("order_123");
        req.setRazorpayPaymentId(paymentId);
        req.setRazorpaySignature(hmacSha256Hex("order_123|" + paymentId, KEY_SECRET));

        PaymentStatusResponse status = paymentService.verifyPayment(req, "buyer@example.com");

        assertTrue(user.isPremium());
        assertTrue(status.isPremium());
        assertEquals("LIFETIME", status.getPlanType());
        assertEquals("order_123", status.getActiveOrderId());
        assertEquals(paymentId, status.getActivePaymentId());
        assertEquals("PAID", createdOrder.getStatus());
        assertTrue(createdOrder.isActive());
        assertNull(createdOrder.getExpiryDate());
    }

    @Test
    void verifyPaymentRejectsInvalidSignature() {
        VerifyOrderRequest req = new VerifyOrderRequest();
        req.setRazorpayOrderId("order_123");
        req.setRazorpayPaymentId("pay_999");
        req.setRazorpaySignature("invalid_sig");

        assertThrows(SecurityException.class,
                () -> paymentService.verifyPayment(req, "buyer@example.com"));
        assertFalse(user.isPremium());
    }

    @Test
    void webhookOrderPaidActivatesLifetimeIdempotently() throws Exception {
        String webhookPayload = new JSONObject()
                .put("event", "order.paid")
                .put("payload", new JSONObject()
                        .put("order", new JSONObject()
                                .put("entity", new JSONObject()
                                        .put("id", "order_123")
                                        .put("status", "paid")
                                        .put("amount_paid", 9900)
                                        .put("currency", "INR")))
                        .put("payment", new JSONObject()
                                .put("entity", new JSONObject()
                                        .put("id", "pay_webhook_1"))))
                .toString();

        String signature = hmacSha256Hex(webhookPayload, WEBHOOK_SECRET);
        paymentService.handleWebhook(webhookPayload, signature);

        assertTrue(user.isPremium());
        assertEquals("PAID", createdOrder.getStatus());
        assertEquals("pay_webhook_1", createdOrder.getRazorpayPaymentId());
        assertTrue(createdOrder.isActive());
        assertNull(createdOrder.getExpiryDate());
    }

    @Test
    void getPaymentStatusAutoReconcilesCapturedOrder() throws Exception {
        Payment capturedPayment = new Payment(new JSONObject()
                .put("id", "pay_captured_earlier")
                .put("order_id", "order_123")
                .put("amount", 9900)
                .put("currency", "INR")
                .put("status", "captured"));

        when(orderClient.fetchPayments("order_123")).thenReturn(List.of(capturedPayment));

        PaymentStatusResponse status = paymentService.getPaymentStatus("buyer@example.com");

        assertTrue(user.isPremium());
        assertTrue(status.isPremium());
        assertEquals("pay_captured_earlier", createdOrder.getRazorpayPaymentId());
        assertEquals("RECONCILED", createdOrder.getVerifiedVia());
    }

    private static String hmacSha256Hex(String data, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        mac.init(key);
        byte[] hash = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            String h = Integer.toHexString(0xff & b);
            if (h.length() == 1) {
                hex.append('0');
            }
            hex.append(h);
        }
        return hex.toString();
    }
}
