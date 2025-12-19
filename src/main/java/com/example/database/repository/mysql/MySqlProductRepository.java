package com.example.database.repository.mysql;

import com.example.database.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MySqlProductRepository extends JpaRepository<Product, String> {
}
