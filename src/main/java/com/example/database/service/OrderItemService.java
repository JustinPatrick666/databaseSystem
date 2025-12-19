package com.example.database.service;

import com.example.database.entity.OrderItem;

import java.util.List;
import java.util.Optional;

public interface OrderItemService {
    OrderItem create(OrderItem orderItem);
    Optional<OrderItem> getById(OrderItem.OrderItemId id);
    List<OrderItem> listAll();
    OrderItem update(OrderItem.OrderItemId id, OrderItem orderItem);
    void delete(OrderItem.OrderItemId id);
}

