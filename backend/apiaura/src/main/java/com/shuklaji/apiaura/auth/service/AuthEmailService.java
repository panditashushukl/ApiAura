package com.shuklaji.apiaura.auth.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Dispatches authentication-related emails (such as password reset links) when mail is enabled.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthEmailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${app.mail.enabled:true}")
    private boolean mailEnabled;

    @Value("${app.mail.from:no-reply@apiaura.com}")
    private String fromAddress;

    public void sendPasswordResetEmail(
            String toEmail,
            String userName,
            String resetUrl,
            Instant expiresAt
    ) {
        if (!mailEnabled) {
            log.info("Mail delivery disabled; skipping password reset email for {}", toEmail);
            return;
        }

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            log.warn("JavaMailSender bean not available; password reset email not sent for {}", toEmail);
            return;
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(toEmail);
            message.setSubject("Reset your ApiAura password");
            message.setText(
                    "Hi " + userName + ",\n\n"
                            + "Use the link below to reset your ApiAura password (valid until " + expiresAt + " UTC):\n\n"
                            + resetUrl + "\n\n"
                            + "If you did not request this, you can safely ignore this email.\n"
            );
            mailSender.send(message);
        } catch (Exception ex) {
            log.error("Failed to send password reset email to {}: {}", toEmail, ex.getMessage());
        }
    }
}
