package com.example.database.controller;

import com.example.database.entity.Inventory;
import com.example.database.service.InventoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/mysql/inventories")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @PostMapping
    public ResponseEntity<Inventory> create(@RequestBody Inventory inventory) {
        Inventory created = inventoryService.create(inventory);
        return ResponseEntity.created(URI.create("/api/mysql/inventories/" + created.getProductId())).body(created);
    }

    @GetMapping("/{productId}")
    public ResponseEntity<Inventory> get(@PathVariable String productId) {
        return inventoryService.getById(productId).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping
    public ResponseEntity<List<Inventory>> list() {
        return ResponseEntity.ok(inventoryService.listAll());
    }

    @PutMapping("/{productId}")
    public ResponseEntity<Inventory> update(@PathVariable String productId, @RequestBody Inventory inventory) {
        Inventory updated = inventoryService.update(productId, inventory);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{productId}")
    public ResponseEntity<Void> delete(@PathVariable String productId) {
        inventoryService.delete(productId);
        return ResponseEntity.noContent().build();
    }
}

