package com.example.database.controller.admin;

import com.example.database.controller.dto.QueryRequest;
import com.example.database.controller.dto.QueryResult;
import com.example.database.service.AdminSqlConsoleService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;

@RestController
@RequestMapping("/api/admin/sql/console")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSqlConsoleController {

    private final AdminSqlConsoleService service;

    public AdminSqlConsoleController(AdminSqlConsoleService service) {
        this.service = service;
    }

    @PostMapping("/execute")
    public ResponseEntity<?> query(@RequestBody QueryRequest req,
                                   @RequestParam(name = "maxRows", defaultValue = "500") int maxRows) {
        // Basic safety: disallow dangerous statements unless explicitly allowed
        String normalized = req.getSql() == null ? "" : req.getSql().trim().toLowerCase();
        if (normalized.isEmpty()) return ResponseEntity.badRequest().body("sql is required");
        // allow SELECT, SHOW, DESCRIBE, EXPLAIN, and simple update statements when admin
        boolean isAllowed = normalized.startsWith("select") || normalized.startsWith("show") || normalized.startsWith("describe") || normalized.startsWith("explain") || normalized.startsWith("update") || normalized.startsWith("delete") || normalized.startsWith("insert");
        if (!isAllowed) return ResponseEntity.status(403).body("Only basic SELECT/SHOW/DESCRIBE/EXPLAIN/INSERT/UPDATE/DELETE are allowed from the console");

        try {
            QueryResult res = service.executeQuery(req.getSource(), req.getSql(), maxRows);
            return ResponseEntity.ok(res);
        } catch (SQLException e) {
            return ResponseEntity.status(500).body(e.getMessage());
        }
    }
}
