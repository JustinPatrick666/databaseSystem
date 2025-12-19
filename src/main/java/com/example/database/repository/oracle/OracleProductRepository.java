package com.example.database.repository.oracle;

import com.example.database.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OracleProductRepository extends JpaRepository<Product, String> {
}

