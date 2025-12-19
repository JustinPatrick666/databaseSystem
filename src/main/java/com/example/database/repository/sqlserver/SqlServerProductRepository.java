package com.example.database.repository.sqlserver;

import com.example.database.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SqlServerProductRepository extends JpaRepository<Product, String> {
}

