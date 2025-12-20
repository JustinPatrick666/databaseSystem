package com.example.database.service;

import com.example.database.entity.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface OrderService {
    Order create(Order order);
    Optional<Order> getById(String id);
    List<Order> listAll();
    Order update(String id, Order order);
    void delete(String id);
    Order placeOrder(String userId, List<com.example.database.controller.dto.OrderItemRequest> items, String paymentMethod);

    // list orders for a given user with pagination
    Page<Order> listByUser(String userId, Pageable pageable);

    // admin: list all orders with pagination
    Page<Order> listAll(Pageable pageable);
}
