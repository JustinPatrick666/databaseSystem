package com.example.database.repository.mysql;

import com.example.database.entity.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MySqlOrderRepository extends JpaRepository<Order, String> {

    @EntityGraph(attributePaths = {"orderItems", "payment"})
    Page<Order> findByUser_UserId(String userId, Pageable pageable);

    @EntityGraph(attributePaths = {"orderItems", "payment"})
    Page<Order> findAll(Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"orderItems", "payment"})
    List<Order> findAll();

    @EntityGraph(attributePaths = {"orderItems", "payment"})
    Optional<Order> findByOrderId(String orderId);
}
