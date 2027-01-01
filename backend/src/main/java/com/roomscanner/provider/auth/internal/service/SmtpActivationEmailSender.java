package com.roomscanner.provider.auth.internal.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
class SmtpActivationEmailSender implements ActivationEmailSender {
    private final JavaMailSender mailSender;
    private final String from;
    private final String baseUrl;

    SmtpActivationEmailSender(JavaMailSender mailSender,
            @Value("${app.mail.from}") String from,
            @Value("${app.mail.base-url}") String baseUrl) {
        this.mailSender = mailSender;
        this.from = from;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @Override
    public void send(String email, String token) {
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject("Activate your RoomScanner Provider Portal account");
        message.setText("Activate your account within 24 hours:\n\n"
                + baseUrl + "/activate?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8)
                + "\n\nIf you did not create this account, you can ignore this email.");
        mailSender.send(message);
    }
}
