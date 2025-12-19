package com.example.database.controller;

import com.example.database.controller.dto.ProductDto;
import com.example.database.entity.Product;
import com.example.database.service.ProductService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/mysql/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @PostMapping
    public ResponseEntity<Product> create(@RequestBody Product product) {
        Product created = productService.create(product);
        return ResponseEntity.created(URI.create("/api/mysql/products/" + created.getProductId())).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Product> get(@PathVariable String id) {
        return productService.getById(id).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping
    public ResponseEntity<Page<ProductDto>> list(@PageableDefault(size = 20) Pageable pageable) {
        Page<Product> page = productService.list(pageable);
        List<ProductDto> dtos = page.getContent().stream().map(p -> {
            Integer stock = null;
            if (p.getInventory() != null) stock = p.getInventory().getStockQuantity();
            return new ProductDto(p.getProductId(), p.getProductName(), p.getDescription(), p.getPrice(), p.getCategory(), stock, p.getCreatedAt(), p.getUpdatedAt());
        }).collect(Collectors.toList());
        Page<ProductDto> dtoPage = new PageImpl<>(dtos, pageable, page.getTotalElements());
        return ResponseEntity.ok(dtoPage);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Product> update(@PathVariable String id, @RequestBody Product product) {
        Product updated = productService.update(id, product);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        productService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
