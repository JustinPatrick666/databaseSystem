package com.example.database.service;

import com.example.database.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface ProductService {
    Product create(Product product);
    Optional<Product> getById(String id);
    List<Product> listAll();
    Product update(String id, Product product);
    void delete(String id);

    // list products with pagination
    Page<Product> list(Pageable pageable);
}
