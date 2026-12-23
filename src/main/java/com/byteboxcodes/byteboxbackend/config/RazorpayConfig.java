package com.byteboxcodes.byteboxbackend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.razorpay.RazorpayClient;

import lombok.extern.slf4j.Slf4j;

@Configuration
@Slf4j
public class RazorpayConfig {

    @Value("${razorpay.key.id:}")
    private String keyId;

    @Value("${razorpay.key.secret:}")
    private String keySecret;

    @Bean
    public RazorpayClient razorpayClient() throws Exception {
        if (keyId == null || keyId.isBlank() || keySecret == null || keySecret.isBlank()) {
            log.warn("RAZORPAY_KEY_ID or RAZORPAY_KEY_SECRET is not configured. Razorpay API calls will fail until configured.");
            return null;
        }
        return new RazorpayClient(keyId.trim(), keySecret.trim());
    }
}
