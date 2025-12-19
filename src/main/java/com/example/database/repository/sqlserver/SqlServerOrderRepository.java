package com.example.database.repository.sqlserver;

import com.example.database.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SqlServerOrderRepository extends JpaRepository<Order, String> {
}

