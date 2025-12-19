package com.example.database.controller;

import com.example.database.entity.OrderItem;
import com.example.database.service.OrderItemService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/mysql/order-items")
public class OrderItemController {

    private final OrderItemService orderItemService;

    public OrderItemController(OrderItemService orderItemService) {
        this.orderItemService = orderItemService;
    }

    @PostMapping
    public ResponseEntity<OrderItem> create(@RequestBody OrderItem orderItem) {
        OrderItem created = orderItemService.create(orderItem);
        // composite key in body
        return ResponseEntity.created(URI.create("/api/mysql/order-items")).body(created);
    }

    @GetMapping
    public ResponseEntity<List<OrderItem>> list() {
        return ResponseEntity.ok(orderItemService.listAll());
    }

    @GetMapping("/{orderId}/{productId}")
    public ResponseEntity<OrderItem> get(@PathVariable String orderId, @PathVariable String productId) {
        OrderItem.OrderItemId id = new OrderItem.OrderItemId();
        id.setOrderId(orderId);
        id.setProductId(productId);
        return orderItemService.getById(id).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{orderId}/{productId}")
    public ResponseEntity<OrderItem> update(@PathVariable String orderId, @PathVariable String productId, @RequestBody OrderItem orderItem) {
        OrderItem.OrderItemId id = new OrderItem.OrderItemId();
        id.setOrderId(orderId);
        id.setProductId(productId);
        OrderItem updated = orderItemService.update(id, orderItem);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{orderId}/{productId}")
    public ResponseEntity<Void> delete(@PathVariable String orderId, @PathVariable String productId) {
        OrderItem.OrderItemId id = new OrderItem.OrderItemId();
        id.setOrderId(orderId);
        id.setProductId(productId);
        orderItemService.delete(id);
        return ResponseEntity.noContent().build();
    }
}

