package com.example.database.repository.sqlserver;

import com.example.database.entity.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SqlServerOrderItemRepository extends JpaRepository<OrderItem, OrderItem.OrderItemId> {
}

