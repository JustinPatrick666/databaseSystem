package com.example.database.repository.mysql;

import com.example.database.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MySqlOrderRepository extends JpaRepository<Order, String> {
}
