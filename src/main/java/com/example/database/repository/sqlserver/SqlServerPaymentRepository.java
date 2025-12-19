package com.example.database.repository.sqlserver;

import com.example.database.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SqlServerPaymentRepository extends JpaRepository<Payment, String> {
}

