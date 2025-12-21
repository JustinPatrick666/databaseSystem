package com.example.database.controller;

import com.example.database.controller.dto.CheckoutRequest;
import com.example.database.controller.dto.OrderDto;
import com.example.database.controller.dto.OrderItemDto;
import com.example.database.controller.dto.PaymentDto;
import com.example.database.entity.Order;
import com.example.database.entity.Payment;
import com.example.database.entity.User;
import com.example.database.repository.mysql.MySqlUserRepository;
import com.example.database.service.OrderService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/mysql/orders")
public class OrderController {

    private final OrderService orderService;
    private final MySqlUserRepository userRepository;

    public OrderController(OrderService orderService, MySqlUserRepository userRepository) {
        this.orderService = orderService;
        this.userRepository = userRepository;
    }

    @PostMapping
    public ResponseEntity<OrderDto> create(@RequestBody Order order) {
        Order created = orderService.create(order);
        return ResponseEntity.created(URI.create("/api/mysql/orders/" + created.getOrderId())).body(toDto(created));
    }

    @PostMapping("/checkout")
    public ResponseEntity<?> checkout(@RequestBody CheckoutRequest req) {
        try {
            String userId = req.getUserId();
            if (userId == null || userId.isBlank()) {
                Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                if (auth == null || auth.getName() == null) {
                    return ResponseEntity.status(401).body("Unauthorized");
                }
                // find user by username or email
                User u = userRepository.findAll().stream().filter(x -> auth.getName().equals(x.getUsername()) || auth.getName().equals(x.getEmail())).findFirst().orElse(null);
                if (u == null) return ResponseEntity.status(400).body("User not found for authenticated principal");
                userId = u.getUserId();
            }

            Order order = orderService.placeOrder(userId, req.getItems(), req.getPaymentMethod());
            return ResponseEntity.created(URI.create("/api/mysql/orders/" + order.getOrderId())).body(toDto(order));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(ex.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Internal error: " + e.getMessage());
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrderDto> get(@PathVariable String id) {
        return orderService.getById(id).map(o -> ResponseEntity.ok(toDto(o))).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping
    public ResponseEntity<List<OrderDto>> list() {
        List<Order> orders = orderService.listAll();
        List<OrderDto> dtos = orders.stream().map(this::toDto).collect(Collectors.toList());
        return ResponseEntity.ok(dtos);
    }

    @PutMapping("/{id}")
    public ResponseEntity<OrderDto> update(@PathVariable String id, @RequestBody Order order) {
        Order updated = orderService.update(id, order);
        return ResponseEntity.ok(toDto(updated));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        orderService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/history")
    public ResponseEntity<Page<OrderDto>> history(Pageable pageable) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) {
            return ResponseEntity.status(401).build();
        }
        User u = userRepository.findAll().stream().filter(x -> auth.getName().equals(x.getUsername()) || auth.getName().equals(x.getEmail())).findFirst().orElse(null);
        if (u == null) return ResponseEntity.status(400).build();

        Page<Order> page = orderService.listByUser(u.getUserId(), pageable);
        List<OrderDto> dtos = page.getContent().stream().map(this::toDto).collect(Collectors.toList());
        Page<OrderDto> dtoPage = new PageImpl<>(dtos, pageable, page.getTotalElements());
        return ResponseEntity.ok(dtoPage);
    }

    private OrderDto toDto(Order o) {
        List<OrderItemDto> items = o.getOrderItems() == null ? List.of() : o.getOrderItems().stream().map(it -> new OrderItemDto(it.getProductId(), it.getQuantity(), it.getUnitPrice())).collect(Collectors.toList());
        Payment p = o.getPayment();
        PaymentDto pd = p == null ? null : new PaymentDto(p.getPaymentId(), p.getAmount(), p.getPaymentMethod(), p.getStatus(), p.getPaidAt());
        return new OrderDto(o.getOrderId(), o.getTotalAmount(), o.getStatus(), o.getCreatedAt(), o.getUpdatedAt(), items, pd);
    }
}
