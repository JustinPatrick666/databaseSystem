package com.example.database.service.impl;

import com.example.database.entity.OrderItem;
import com.example.database.entity.Order;
import com.example.database.entity.Product;
import com.example.database.repository.mysql.MySqlOrderItemRepository;
import com.example.database.repository.mysql.MySqlOrderRepository;
import com.example.database.repository.mysql.MySqlProductRepository;
import com.example.database.service.OrderItemService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional("mysqlTransactionManager")
public class OrderItemServiceImpl implements OrderItemService {

    private final MySqlOrderItemRepository orderItemRepository;
    private final MySqlOrderRepository orderRepository;
    private final MySqlProductRepository productRepository;

    public OrderItemServiceImpl(MySqlOrderItemRepository orderItemRepository, MySqlOrderRepository orderRepository, MySqlProductRepository productRepository) {
        this.orderItemRepository = orderItemRepository;
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
    }

    @Override
    public OrderItem create(OrderItem orderItem) {
        Order o = orderItem.getOrder();
        if (o != null && o.getOrderId() != null) {
            orderRepository.findById(o.getOrderId()).ifPresent(orderItem::setOrder);
        }
        Product p = orderItem.getProduct();
        if (p != null && p.getProductId() != null) {
            productRepository.findById(p.getProductId()).ifPresent(orderItem::setProduct);
        }
        return orderItemRepository.save(orderItem);
    }

    @Override
    public Optional<OrderItem> getById(OrderItem.OrderItemId id) {
        return orderItemRepository.findById(id);
    }

    @Override
    public List<OrderItem> listAll() {
        return orderItemRepository.findAll();
    }

    @Override
    public OrderItem update(OrderItem.OrderItemId id, OrderItem orderItem) {
        return orderItemRepository.findById(id).map(existing -> {
            existing.setQuantity(orderItem.getQuantity());
            existing.setUnitPrice(orderItem.getUnitPrice());
            return orderItemRepository.save(existing);
        }).orElseThrow(() -> new RuntimeException("OrderItem not found"));
    }

    @Override
    public void delete(OrderItem.OrderItemId id) {
        orderItemRepository.deleteById(id);
    }
}

