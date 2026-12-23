package com.byteboxcodes.byteboxbackend.service.impl;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.byteboxcodes.byteboxbackend.service.EmailService;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class EmailServiceImpl implements EmailService {

    private static final String RESEND_API_URL = "https://api.resend.com/emails";

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Value("${app.frontend.url:https://byteboxcodes.com}")
    private String frontendUrl;

    @Value("${resend.api.key:}")
    private String resendApiKey;

    @Value("${resend.from.email:noreply@byteboxcodes.com}")
    private String resendFromEmail;

    @Value("${resend.from.name:ByteBoxCodes}")
    private String resendFromName;

    @Override
    @Async
    public void sendVerificationEmail(String email, String token) {
        sendVerificationEmail(email, token, null);
    }

    @Override
    @Async
    public void sendVerificationEmail(String email, String token, String frontendBaseUrl) {
        String verificationLink = buildFrontendLink(frontendBaseUrl, "/verify?token=" + token);
        String subject = "Verify Your Email - ByteBoxCodes";
        String text = "Click the link below to verify your email:\n\n"
                + verificationLink
                + "\n\nThis link expires in 1 hour.";
        String html = buildEmailHtml(
                "Verify your email address",
                "Thanks for signing up for ByteBoxCodes. Click the button below to verify your email and activate your account.",
                "Verify Email",
                verificationLink,
                "This link expires in 1 hour.");

        sendEmail(email, subject, text, html);
    }

    @Override
    @Async
    public void sendPasswordResetEmail(String email, String token) {
        sendPasswordResetEmail(email, token, null);
    }

    @Override
    @Async
    public void sendPasswordResetEmail(String email, String token, String frontendBaseUrl) {
        String resetLink = buildFrontendLink(frontendBaseUrl, "/reset-password?token=" + token);
        String subject = "Reset Your Password - ByteBoxCodes";
        String text = "Click the link below to reset your password:\n\n"
                + resetLink
                + "\n\nThis link expires in 1 hour if not used.";
        String html = buildEmailHtml(
                "Reset your password",
                "We received a request to reset your ByteBoxCodes password. Click the button below to choose a new password.",
                "Reset Password",
                resetLink,
                "This link expires in 1 hour. If you did not request this, you can safely ignore this email.");

        sendEmail(email, subject, text, html);
    }

    private void sendEmail(String to, String subject, String text, String html) {
        if (!hasText(resendApiKey)) {
            log.warn("RESEND_API_KEY is not configured; skipping email to {}", to);
            return;
        }

        String fromHeader = hasText(resendFromName)
                ? resendFromName.trim() + " <" + resendFromEmail.trim() + ">"
                : resendFromEmail.trim();

        String jsonBody = "{"
                + "\"from\":\"" + escapeJson(fromHeader) + "\","
                + "\"to\":[\"" + escapeJson(to) + "\"],"
                + "\"subject\":\"" + escapeJson(subject) + "\","
                + "\"text\":\"" + escapeJson(text) + "\","
                + "\"html\":\"" + escapeJson(html) + "\""
                + "}";

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(RESEND_API_URL))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + resendApiKey.trim())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();

            HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Resend API failed for {} ({}): {}", to, response.statusCode(), response.body());
                return;
            }
            log.info("Email sent via Resend to {}", to);
        } catch (Exception ex) {
            log.error("Failed to send email via Resend to {}: {}", to, ex.getMessage(), ex);
        }
    }

    private String buildFrontendLink(String overrideBaseUrl, String path) {
        String base = hasText(overrideBaseUrl)
                ? overrideBaseUrl.trim()
                : (hasText(frontendUrl) ? frontendUrl.trim() : "https://byteboxcodes.com");
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + path;
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private String escapeJson(String input) {
        if (input == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length() + 16);
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    private String buildEmailHtml(String heading, String body, String buttonLabel, String actionUrl, String footer) {
        return """
                <div style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; max-width: 520px; margin: 0 auto; padding: 24px; background: #ffffff; color: #111827; border: 1px solid #e5e7eb; border-radius: 12px;">
                  <h2 style="margin: 0 0 12px; font-size: 20px; font-weight: 700;">%s</h2>
                  <p style="margin: 0 0 20px; font-size: 14px; line-height: 1.6; color: #4b5563;">%s</p>
                  <a href="%s" style="display: inline-block; padding: 12px 22px; background: #f97316; color: #ffffff; text-decoration: none; font-weight: 600; font-size: 14px; border-radius: 8px;">%s</a>
                  <p style="margin: 20px 0 8px; font-size: 12px; color: #6b7280;">If the button doesn't work, copy and paste this link:</p>
                  <p style="margin: 0 0 16px; font-size: 12px; word-break: break-all; color: #2563eb;">%s</p>
                  <p style="margin: 0; font-size: 12px; color: #9ca3af;">%s</p>
                </div>
                """.formatted(heading, body, actionUrl, buttonLabel, actionUrl, footer);
    }
}
