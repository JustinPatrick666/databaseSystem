package com.example.database.service;

import com.example.database.entity.Payment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface PaymentService {
    Payment create(Payment payment);
    Optional<Payment> getById(String id);
    List<Payment> listAll();
    Payment update(String id, Payment payment);
    void delete(String id);

    // list payments with pagination
    Page<Payment> list(Pageable pageable);
}
