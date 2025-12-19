package com.example.database.repository.oracle;

import com.example.database.entity.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OracleOrderItemRepository extends JpaRepository<OrderItem, OrderItem.OrderItemId> {
}

