package com.example.database.repository.mysql;

import com.example.database.entity.Payment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MySqlPaymentRepository extends JpaRepository<Payment, String> {

    @EntityGraph(attributePaths = {"order"})
    Page<Payment> findAll(Pageable pageable);
}
