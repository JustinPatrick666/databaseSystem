package com.example.database.controller;

import com.example.database.scheduler.DataSyncScheduler;
import com.example.database.service.EmailService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/email")
public class AdminEmailController {

    @Autowired
    private EmailService emailService;

    @Autowired
    private DataSyncScheduler dataSyncScheduler;

    @PostMapping("/test")
    public ResponseEntity<String> sendTestEmail() {
        String to = "1748486943@qq.com"; // send test to conflict notify or to configured
        String subject = "Test email from DataSync";
        String body = "This is a test email generated at " + java.time.Instant.now();
        emailService.sendConflictAlert(subject, body, to);
        return ResponseEntity.ok("Test email requested to " + to);
    }

    @PostMapping("/trigger-sync")
    public ResponseEntity<String> triggerSyncNow() {
        dataSyncScheduler.triggerSyncNow();
        return ResponseEntity.ok("Sync triggered");
    }
}

