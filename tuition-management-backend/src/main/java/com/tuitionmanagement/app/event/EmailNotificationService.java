package com.tuitionmanagement.app.event;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailNotificationService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final MeterRegistry meterRegistry;

    @Value("${app.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${app.mail.from:noreply@tuitiondesk.local}")
    private String fromAddress;

    public void sendEmail(String recipientEmail, String subject, String body) {
        if (!mailEnabled || recipientEmail == null || recipientEmail.isBlank()) {
            return;
        }
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            return;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(recipientEmail);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
            meterRegistry.counter("tuition.mail.sent", "outcome", "success").increment();
        } catch (MailException exception) {
            meterRegistry.counter("tuition.mail.sent", "outcome", "failure").increment();
            log.warn("Failed to deliver email notification to {}: {}", recipientEmail, exception.getMessage());
        }
    }
}
