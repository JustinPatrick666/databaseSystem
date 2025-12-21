package com.example.database.service.impl;

import com.example.database.controller.dto.OrderItemRequest;
import com.example.database.entity.*;
import com.example.database.repository.mysql.*;
import com.example.database.service.IdGeneratorService;
import com.example.database.service.OrderService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@Transactional("mysqlTransactionManager")
public class OrderServiceImpl implements OrderService {

    private final MySqlOrderRepository orderRepository;
    private final MySqlUserRepository userRepository;
    private final MySqlProductRepository productRepository;
    private final MySqlInventoryRepository inventoryRepository;
    private final MySqlOrderItemRepository orderItemRepository;
    private final MySqlPaymentRepository paymentRepository;
    private final IdGeneratorService idGeneratorService;

    public OrderServiceImpl(MySqlOrderRepository orderRepository, MySqlUserRepository userRepository,
                            MySqlProductRepository productRepository, MySqlInventoryRepository inventoryRepository,
                            MySqlOrderItemRepository orderItemRepository, MySqlPaymentRepository paymentRepository,
                            IdGeneratorService idGeneratorService) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.orderItemRepository = orderItemRepository;
        this.paymentRepository = paymentRepository;
        this.idGeneratorService = idGeneratorService;
    }

    @Override
    public Order create(Order order) {
        // ensure user exists
        User u = order.getUser();
        if (u != null && u.getUserId() != null) {
            userRepository.findById(u.getUserId()).ifPresent(order::setUser);
        }
        return orderRepository.save(order);
    }

    @Override
    public Optional<Order> getById(String id) {
        return orderRepository.findByOrderId(id);
    }

    @Override
    public List<Order> listAll() {
        return orderRepository.findAll();
    }

    @Override
    public Order update(String id, Order order) {
        return orderRepository.findById(id).map(existing -> {
            existing.setStatus(order.getStatus());
            existing.setTotalAmount(order.getTotalAmount());
            return orderRepository.save(existing);
        }).orElseThrow(() -> new RuntimeException("Order not found"));
    }

    @Override
    public void delete(String id) {
        orderRepository.deleteById(id);
    }

    @Override
    public org.springframework.data.domain.Page<Order> listByUser(String userId, org.springframework.data.domain.Pageable pageable) {
        return orderRepository.findByUser_UserId(userId, pageable);
    }

    @Override
    public org.springframework.data.domain.Page<Order> listAll(org.springframework.data.domain.Pageable pageable) {
        return orderRepository.findAll(pageable);
    }

    @Override
    public Order placeOrder(String userId, List<OrderItemRequest> items, String paymentMethod) {
        // validate user
        User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("User not found"));

        // prepare order
        Order order = new Order();
        // assign order id using generator
        order.setOrderId(idGeneratorService.generateOrderId());
        order.setUser(user);
        order.setStatus("pending");
        order.setTotalAmount(BigDecimal.ZERO);

        List<OrderItem> orderItems = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;

        // check inventory and prepare order items
        for (OrderItemRequest req : items) {
            Product product = productRepository.findById(req.getProductId()).orElseThrow(() -> new RuntimeException("Product not found: " + req.getProductId()));
            Inventory inv = inventoryRepository.findById(product.getProductId()).orElseThrow(() -> new RuntimeException("Inventory not found for product: " + product.getProductId()));
            int qty = req.getQuantity() == null ? 0 : req.getQuantity();
            if (qty <= 0) throw new RuntimeException("Invalid quantity for product " + product.getProductId());
            if (inv.getStockQuantity() < qty) throw new RuntimeException("Insufficient stock for product " + product.getProductId());

            // deduct inventory
            inv.setStockQuantity(inv.getStockQuantity() - qty);
            inventoryRepository.save(inv);

            OrderItem oi = new OrderItem();
            oi.setOrderId(order.getOrderId()); // now non-null
            oi.setProductId(product.getProductId());
            oi.setProduct(product);
            oi.setQuantity(qty);
            oi.setUnitPrice(product.getPrice());

            orderItems.add(oi);
            total = total.add(product.getPrice().multiply(BigDecimal.valueOf(qty)));
        }

        order.setTotalAmount(total);
        order.setStatus("paid"); // mark paid since we simulate payment

        // persist order (orderItems cascade will save items if we set relation)
        Order savedOrder = orderRepository.save(order);

        // attach order reference to items and save
        for (OrderItem oi : orderItems) {
            oi.setOrder(savedOrder);
            // ensure composite key fields
            oi.setOrderId(savedOrder.getOrderId());
            orderItemRepository.save(oi);
        }

        // create simulated payment
        Payment payment = new Payment();
        payment.setOrder(savedOrder);
        payment.setAmount(total);
        payment.setPaymentMethod(paymentMethod == null ? "credit_card" : paymentMethod);
        payment.setStatus("success");
        payment.setPaidAt(LocalDateTime.now());
        paymentRepository.save(payment);

        // attach payment to order and update
        savedOrder.setPayment(payment);
        savedOrder.setStatus("paid");
        savedOrder.setTotalAmount(total);
        savedOrder = orderRepository.save(savedOrder);

        return savedOrder;
    }
}
