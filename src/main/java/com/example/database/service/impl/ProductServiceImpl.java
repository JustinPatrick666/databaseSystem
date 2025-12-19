package com.example.database.service.impl;

import com.example.database.entity.Product;
import com.example.database.repository.mysql.MySqlProductRepository;
import com.example.database.service.IdGeneratorService;
import com.example.database.service.ProductService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional("mysqlTransactionManager")
public class ProductServiceImpl implements ProductService {

    private final MySqlProductRepository productRepository;
    private final IdGeneratorService idGeneratorService;

    public ProductServiceImpl(MySqlProductRepository productRepository, IdGeneratorService idGeneratorService) {
        this.productRepository = productRepository;
        this.idGeneratorService = idGeneratorService;
    }

    @Override
    public Product create(Product product) {
        if (product.getProductId() == null || product.getProductId().isBlank()) {
            product.setProductId(idGeneratorService.generateProductId());
        }
        return productRepository.save(product);
    }

    @Override
    public Optional<Product> getById(String id) {
        return productRepository.findById(id);
    }

    @Override
    public List<Product> listAll() {
        return productRepository.findAll();
    }

    @Override
    public Product update(String id, Product product) {
        return productRepository.findById(id).map(existing -> {
            existing.setProductName(product.getProductName());
            existing.setDescription(product.getDescription());
            existing.setPrice(product.getPrice());
            existing.setCategory(product.getCategory());
            return productRepository.save(existing);
        }).orElseThrow(() -> new RuntimeException("Product not found"));
    }

    @Override
    public void delete(String id) {
        productRepository.deleteById(id);
    }

    @Override
    public Page<Product> list(Pageable pageable) {
        return productRepository.findAll(pageable);
    }
}
