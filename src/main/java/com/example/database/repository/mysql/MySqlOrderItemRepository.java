package com.example.database.repository.mysql;

import com.example.database.entity.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MySqlOrderItemRepository extends JpaRepository<OrderItem, OrderItem.OrderItemId> {
}
