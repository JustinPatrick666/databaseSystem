package com.example.database.repository.oracle;

import com.example.database.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OracleOrderRepository extends JpaRepository<Order, String> {
}

