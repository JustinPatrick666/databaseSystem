package com.example.database.repository.mysql;

import com.example.database.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MySqlPaymentRepository extends JpaRepository<Payment, String> {
}
