package com.example.database.controller;

import com.example.database.controller.dto.OrderItemDto;
import com.example.database.entity.OrderItem;
import com.example.database.service.OrderItemService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/mysql/order-items")
public class OrderItemController {

    private final OrderItemService orderItemService;

    public OrderItemController(OrderItemService orderItemService) {
        this.orderItemService = orderItemService;
    }

    @PostMapping
    public ResponseEntity<OrderItemDto> create(@RequestBody OrderItem orderItem) {
        OrderItem created = orderItemService.create(orderItem);
        OrderItemDto dto = toDto(created);
        return ResponseEntity.created(URI.create("/api/mysql/order-items")).body(dto);
    }

    @GetMapping
    public ResponseEntity<List<OrderItemDto>> list() {
        List<OrderItem> list = orderItemService.listAll();
        List<OrderItemDto> dtos = list.stream().map(this::toDto).collect(Collectors.toList());
        return ResponseEntity.ok(dtos);
    }

    @GetMapping("/{orderId}/{productId}")
    public ResponseEntity<OrderItemDto> get(@PathVariable String orderId, @PathVariable String productId) {
        OrderItem.OrderItemId id = new OrderItem.OrderItemId();
        id.setOrderId(orderId);
        id.setProductId(productId);
        return orderItemService.getById(id).map(o -> ResponseEntity.ok(toDto(o))).orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{orderId}/{productId}")
    public ResponseEntity<OrderItemDto> update(@PathVariable String orderId, @PathVariable String productId, @RequestBody OrderItem orderItem) {
        OrderItem.OrderItemId id = new OrderItem.OrderItemId();
        id.setOrderId(orderId);
        id.setProductId(productId);
        OrderItem updated = orderItemService.update(id, orderItem);
        return ResponseEntity.ok(toDto(updated));
    }

    @DeleteMapping("/{orderId}/{productId}")
    public ResponseEntity<Void> delete(@PathVariable String orderId, @PathVariable String productId) {
        OrderItem.OrderItemId id = new OrderItem.OrderItemId();
        id.setOrderId(orderId);
        id.setProductId(productId);
        orderItemService.delete(id);
        return ResponseEntity.noContent().build();
    }

    private OrderItemDto toDto(OrderItem oi) {
        return new OrderItemDto(oi.getProductId(), oi.getQuantity(), oi.getUnitPrice());
    }
}
