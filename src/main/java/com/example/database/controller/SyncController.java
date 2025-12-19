package com.example.database.controller;

import com.example.database.scheduler.DataSyncScheduler;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class SyncController {

    private final DataSyncScheduler dataSyncScheduler;

    public SyncController(DataSyncScheduler dataSyncScheduler) {
        this.dataSyncScheduler = dataSyncScheduler;
    }

    // 手动触发同步，仅限管理员（本地调试可临时放行）
    @PostMapping("/sync")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> triggerSync() {
        dataSyncScheduler.syncDataFromMySql();
        return ResponseEntity.ok("Sync triggered");
    }
}

