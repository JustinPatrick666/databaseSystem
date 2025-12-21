package com.example.database.controller.admin;

import com.example.database.dto.SyncEvent;
import com.example.database.scheduler.DataSyncScheduler;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/admin/sync")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSyncController {

    private final DataSyncScheduler scheduler;

    public AdminSyncController(DataSyncScheduler scheduler) {
        this.scheduler = scheduler;
    }

    @PostMapping("/trigger")
    public ResponseEntity<?> trigger() {
        scheduler.triggerSyncNow();
        return ResponseEntity.accepted().body("sync scheduled");
    }

    @GetMapping("/status")
    public ResponseEntity<?> status() {
        Instant last = scheduler.getLastRunAt();
        String status = scheduler.getLastRunStatus();
        boolean cleanup = scheduler.isCleanupEnabled();
        return ResponseEntity.ok(new SyncStatusDto(last, status, cleanup));
    }

    @PostMapping("/cleanup")
    public ResponseEntity<?> setCleanup(@RequestParam("enabled") boolean enabled) {
        scheduler.setCleanupEnabled(enabled);
        return ResponseEntity.ok("cleanupEnabled=" + enabled);
    }

    @GetMapping("/audit")
    public ResponseEntity<?> audits(@RequestParam(name = "page", defaultValue = "0") int page,
                                    @RequestParam(name = "size", defaultValue = "50") int size) {
        if (page < 0) page = 0;
        if (size <= 0) size = 50;
        List<SyncEvent> events = scheduler.getRecentEvents(page, size);
        return ResponseEntity.ok(events);
    }

    static class SyncStatusDto {
        public Instant lastRunAt;
        public String lastRunStatus;
        public boolean cleanupEnabled;
        public SyncStatusDto(Instant lastRunAt, String lastRunStatus, boolean cleanupEnabled) {
            this.lastRunAt = lastRunAt;
            this.lastRunStatus = lastRunStatus;
            this.cleanupEnabled = cleanupEnabled;
        }
    }
}

