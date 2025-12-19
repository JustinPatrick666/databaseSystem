package com.example.database.repository.oracle;

import com.example.database.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OraclePaymentRepository extends JpaRepository<Payment, String> {
}

