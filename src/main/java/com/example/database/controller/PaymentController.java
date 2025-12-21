package com.example.database.controller;

import com.example.database.controller.dto.PaymentListDto;
import com.example.database.entity.Payment;
import com.example.database.service.PaymentService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/mysql/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<PaymentListDto> create(@RequestBody Payment payment) {
        Payment created = paymentService.create(payment);
        PaymentListDto dto = toDto(created);
        return ResponseEntity.created(URI.create("/api/mysql/payments/" + created.getPaymentId())).body(dto);
    }

    @GetMapping("/{id}")
    public ResponseEntity<PaymentListDto> get(@PathVariable String id) {
        return paymentService.getById(id).map(p -> ResponseEntity.ok(toDto(p))).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping
    public ResponseEntity<Page<PaymentListDto>> list(Pageable pageable) {
        Page<Payment> page = paymentService.list(pageable);
        List<PaymentListDto> dtos = page.getContent().stream().map(this::toDto).collect(Collectors.toList());
        Page<PaymentListDto> dtoPage = new PageImpl<>(dtos, pageable, page.getTotalElements());
        return ResponseEntity.ok(dtoPage);
    }

    @PutMapping("/{id}")
    public ResponseEntity<PaymentListDto> update(@PathVariable String id, @RequestBody Payment payment) {
        Payment updated = paymentService.update(id, payment);
        return ResponseEntity.ok(toDto(updated));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        paymentService.delete(id);
        return ResponseEntity.noContent().build();
    }

    private PaymentListDto toDto(Payment p) {
        String orderId = (p.getOrder() == null) ? null : p.getOrder().getOrderId();
        return new PaymentListDto(p.getPaymentId(), orderId, p.getAmount(), p.getPaymentMethod(), p.getStatus(), p.getPaidAt(), p.getCreatedAt());
    }
}
