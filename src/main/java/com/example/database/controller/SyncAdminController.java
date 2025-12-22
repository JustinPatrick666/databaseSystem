package com.example.database.controller;

import com.example.database.dto.SyncEvent;
import com.example.database.scheduler.DataSyncScheduler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/admin/sync")
public class SyncAdminController {

    @Autowired
    private DataSyncScheduler scheduler;

    @GetMapping("/status")
    public ResponseEntity<Map<String,Object>> status() {
        Map<String,Object> m = new HashMap<>();
        m.put("lastRunAt", scheduler.getLastRunAt());
        m.put("lastRunStatus", scheduler.getLastRunStatus());
        m.put("cleanupEnabled", scheduler.isCleanupEnabled());
        m.put("now", Instant.now());
        return ResponseEntity.ok(m);
    }

    @PostMapping("/trigger")
    public ResponseEntity<String> trigger() {
        scheduler.triggerSyncNow();
        return ResponseEntity.ok("sync_triggered");
    }

    @PostMapping("/cleanup/{enabled}")
    public ResponseEntity<String> setCleanup(@PathVariable boolean enabled) {
        scheduler.setCleanupEnabled(enabled);
        return ResponseEntity.ok("cleanup_set_to_" + enabled);
    }

    @GetMapping("/events")
    public ResponseEntity<List<SyncEvent>> events(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(scheduler.getRecentEvents(page, size));
    }

    @GetMapping("/events/all")
    public ResponseEntity<List<SyncEvent>> allEvents() {
        return ResponseEntity.ok(scheduler.listAllRecentEvents());
    }

    @PostMapping("/events/{id}/ack")
    public ResponseEntity<String> ack(@PathVariable String id) {
        boolean ok = scheduler.acknowledgeEvent(id);
        if (!ok) return ResponseEntity.notFound().build();
        return ResponseEntity.ok("acknowledged");
    }
}

