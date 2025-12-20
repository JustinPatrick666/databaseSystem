package com.example.database.controller.admin;

import com.example.database.controller.admin.dto.AdminSqlRequest;
import com.example.database.controller.admin.dto.AdminSqlResponse;
import com.example.database.service.AdminSqlService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/sql")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSqlController {

    private final AdminSqlService adminSqlService;

    public AdminSqlController(AdminSqlService adminSqlService) {
        this.adminSqlService = adminSqlService;
    }

    @PostMapping("/query")
    public ResponseEntity<?> query(@RequestBody AdminSqlRequest req) {
        try {
            AdminSqlResponse resp = adminSqlService.execute(req);
            return ResponseEntity.ok(resp);
        } catch (IllegalArgumentException ia) {
            return ResponseEntity.badRequest().body(ia.getMessage());
        } catch (Exception ex) {
            return ResponseEntity.status(500).body("Execution error: " + ex.getMessage());
        }
    }
}

