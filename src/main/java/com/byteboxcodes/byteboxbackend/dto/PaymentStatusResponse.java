package com.byteboxcodes.byteboxbackend.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentStatusResponse {
    private boolean isPremium;
    private String planType;
    private String activeOrderId;
    private String activePaymentId;
    private String paidAt;
    private List<PaymentHistoryItem> history;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PaymentHistoryItem {
        private String id;
        private String orderId;
        private String paymentId;
        private String subscriptionId;
        private String planType;
        private Integer amountPaise;
        private String currency;
        private String status;
        private String paidAt;
        private String expiryDate;
        private boolean active;
    }
}
