package com.example.database.repository.mysql;

import com.example.database.entity.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MySqlOrderRepository extends JpaRepository<Order, String> {

    @EntityGraph(attributePaths = {"orderItems", "payment"})
    Page<Order> findByUser_UserId(String userId, Pageable pageable);

    @EntityGraph(attributePaths = {"orderItems", "payment"})
    Page<Order> findAll(Pageable pageable);
}
