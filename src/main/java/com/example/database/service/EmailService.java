package com.example.database.service;

public interface EmailService {
    /**
     * Send a simple conflict alert email to the specified recipient.
     * Implementations should degrade gracefully if mail is not configured.
     */
    void sendConflictAlert(String subject, String body, String to);
}
