package com.byteboxcodes.byteboxbackend.dto;

import lombok.Data;

@Data
public class VerifyOrderRequest {
    private String razorpayOrderId;
    private String razorpayPaymentId;
    private String razorpaySignature;
}
