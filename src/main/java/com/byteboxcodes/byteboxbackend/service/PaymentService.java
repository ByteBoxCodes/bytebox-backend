package com.byteboxcodes.byteboxbackend.service;

import com.byteboxcodes.byteboxbackend.dto.CreateOrderResponse;
import com.byteboxcodes.byteboxbackend.dto.PaymentStatusResponse;
import com.byteboxcodes.byteboxbackend.dto.VerifyOrderRequest;

public interface PaymentService {

    CreateOrderResponse createOrder(String email) throws Exception;

    PaymentStatusResponse verifyPayment(VerifyOrderRequest request, String email) throws Exception;

    void handleWebhook(String rawPayload, String signature) throws Exception;

    PaymentStatusResponse getPaymentStatus(String email);
}
