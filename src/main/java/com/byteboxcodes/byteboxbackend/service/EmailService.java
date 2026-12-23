package com.byteboxcodes.byteboxbackend.service;

public interface EmailService {
    void sendVerificationEmail(String email, String token);

    default void sendVerificationEmail(String email, String token, String frontendBaseUrl) {
        sendVerificationEmail(email, token);
    }

    void sendPasswordResetEmail(String email, String token);

    default void sendPasswordResetEmail(String email, String token, String frontendBaseUrl) {
        sendPasswordResetEmail(email, token);
    }
}
