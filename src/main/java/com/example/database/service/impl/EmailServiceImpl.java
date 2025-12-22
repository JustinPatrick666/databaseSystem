package com.example.database.service.impl;

import com.example.database.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailServiceImpl implements EmailService {
    private static final Logger logger = LoggerFactory.getLogger(EmailServiceImpl.class);

    @Autowired(required = false)
    private JavaMailSender mailSender; // optional - if not configured we will log instead

    @Value("${spring.mail.from:}")
    private String mailFrom;

    @Override
    public void sendConflictAlert(String subject, String body, String to) {
        if (mailSender == null) {
            logger.warn("Mail sender not configured - conflict email not sent. subject={} to={}", subject, to);
            logger.info("EMAIL BODY:\n{}", body);
            return;
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setTo(to);
            if (mailFrom != null && !mailFrom.isBlank()) msg.setFrom(mailFrom);
            msg.setSubject(subject);
            msg.setText(body);
            // from address will come from mail properties
            mailSender.send(msg);
            logger.info("Conflict email sent to {}: {}", to, subject);
        } catch (Exception e) {
            logger.error("Failed to send conflict email to {} subject={}", to, subject, e);
        }
    }
}
