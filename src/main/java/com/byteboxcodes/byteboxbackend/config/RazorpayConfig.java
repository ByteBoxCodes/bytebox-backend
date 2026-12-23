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

    @Value("${razorpay.webhook.secret:}")
    private String webhookSecret;

    @Bean
    public RazorpayClient razorpayClient() throws Exception {
        if (keyId == null || keyId.isBlank() || keySecret == null || keySecret.isBlank()) {
            log.warn("RAZORPAY_KEY_ID or RAZORPAY_KEY_SECRET is not configured. Razorpay API calls will fail until configured.");
            return null;
        }
        String trimmedKey = keyId.trim();
        log.info("Initializing RazorpayClient (keyId={}, secretConfigured={}, webhookSecretConfigured={})",
                trimmedKey,
                true,
                webhookSecret != null && !webhookSecret.isBlank());
        return new RazorpayClient(trimmedKey, keySecret.trim());
    }
}
