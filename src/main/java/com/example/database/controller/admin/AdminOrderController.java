package com.example.database.controller.admin;

import com.example.database.controller.dto.OrderDto;
import com.example.database.controller.dto.OrderItemDto;
import com.example.database.controller.dto.PaymentDto;
import com.example.database.entity.Order;
import com.example.database.entity.Payment;
import com.example.database.service.OrderService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin/orders")
@PreAuthorize("hasRole('ADMIN')")
public class AdminOrderController {

    private final OrderService orderService;

    public AdminOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public Page<OrderDto> listAll(Pageable pageable) {
        Page<Order> page = orderService.listAll(pageable);
        List<OrderDto> dtos = page.getContent().stream().map(this::toDto).collect(Collectors.toList());
        return new PageImpl<>(dtos, pageable, page.getTotalElements());
    }

    private OrderDto toDto(Order o) {
        List<OrderItemDto> items = o.getOrderItems() == null ? List.of() : o.getOrderItems().stream().map(it -> new OrderItemDto(it.getProductId(), it.getQuantity(), it.getUnitPrice())).collect(Collectors.toList());
        Payment p = o.getPayment();
        PaymentDto pd = p == null ? null : new PaymentDto(p.getPaymentId(), p.getAmount(), p.getPaymentMethod(), p.getStatus(), p.getPaidAt());
        return new OrderDto(o.getOrderId(), o.getTotalAmount(), o.getStatus(), o.getCreatedAt(), o.getUpdatedAt(), items, pd);
    }
}
