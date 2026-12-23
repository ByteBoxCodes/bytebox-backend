package com.byteboxcodes.byteboxbackend.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.byteboxcodes.byteboxbackend.dto.ApiResponse;
import com.byteboxcodes.byteboxbackend.dto.CreateOrderResponse;
import com.byteboxcodes.byteboxbackend.dto.PaymentStatusResponse;
import com.byteboxcodes.byteboxbackend.dto.VerifyOrderRequest;
import com.byteboxcodes.byteboxbackend.service.PaymentService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/payment")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    private String currentEmail() {
        return (String) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    @PostMapping("/create-order")
    public ResponseEntity<CreateOrderResponse> createOrder() throws Exception {
        return ResponseEntity.ok(paymentService.createOrder(currentEmail()));
    }

    @PostMapping("/verify")
    public ResponseEntity<ApiResponse<PaymentStatusResponse>> verify(@RequestBody VerifyOrderRequest req)
            throws Exception {
        PaymentStatusResponse status = paymentService.verifyPayment(req, currentEmail());
        return ResponseEntity.ok(ApiResponse.<PaymentStatusResponse>builder()
                .success(true)
                .message("Payment verified and Lifetime PRO activated")
                .data(status)
                .build());
    }

    @PostMapping("/webhook")
    public ResponseEntity<ApiResponse<String>> webhook(
            @RequestBody String rawPayload,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature) throws Exception {
        paymentService.handleWebhook(rawPayload, signature);
        return ResponseEntity.ok(ApiResponse.<String>builder()
                .success(true)
                .message("Webhook processed")
                .data("OK")
                .build());
    }

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<PaymentStatusResponse>> status() {
        return ResponseEntity.ok(ApiResponse.<PaymentStatusResponse>builder()
                .success(true)
                .message("Payment status fetched")
                .data(paymentService.getPaymentStatus(currentEmail()))
                .build());
    }
}
