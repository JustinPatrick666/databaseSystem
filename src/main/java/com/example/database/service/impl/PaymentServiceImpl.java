package com.example.database.service.impl;

import com.example.database.entity.Payment;
import com.example.database.entity.Order;
import com.example.database.repository.mysql.MySqlPaymentRepository;
import com.example.database.repository.mysql.MySqlOrderRepository;
import com.example.database.service.PaymentService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional("mysqlTransactionManager")
public class PaymentServiceImpl implements PaymentService {

    private final MySqlPaymentRepository paymentRepository;
    private final MySqlOrderRepository orderRepository;

    public PaymentServiceImpl(MySqlPaymentRepository paymentRepository, MySqlOrderRepository orderRepository) {
        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
    }

    @Override
    public Payment create(Payment payment) {
        Order o = payment.getOrder();
        if (o != null && o.getOrderId() != null) {
            orderRepository.findById(o.getOrderId()).ifPresent(payment::setOrder);
        }
        return paymentRepository.save(payment);
    }

    @Override
    public Optional<Payment> getById(String id) {
        return paymentRepository.findById(id);
    }

    @Override
    public List<Payment> listAll() {
        return paymentRepository.findAll();
    }

    @Override
    public Payment update(String id, Payment payment) {
        return paymentRepository.findById(id).map(existing -> {
            existing.setAmount(payment.getAmount());
            existing.setPaymentMethod(payment.getPaymentMethod());
            existing.setStatus(payment.getStatus());
            existing.setPaidAt(payment.getPaidAt());
            return paymentRepository.save(existing);
        }).orElseThrow(() -> new RuntimeException("Payment not found"));
    }

    @Override
    public void delete(String id) {
        paymentRepository.deleteById(id);
    }

    @Override
    public Page<Payment> list(Pageable pageable) {
        return paymentRepository.findAll(pageable);
    }
}
