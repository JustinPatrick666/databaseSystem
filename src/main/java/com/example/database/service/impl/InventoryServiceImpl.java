package com.example.database.service.impl;

import com.example.database.entity.Inventory;
import com.example.database.entity.Product;
import com.example.database.repository.mysql.MySqlInventoryRepository;
import com.example.database.repository.mysql.MySqlProductRepository;
import com.example.database.service.InventoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional("mysqlTransactionManager")
public class InventoryServiceImpl implements InventoryService {

    private final MySqlInventoryRepository inventoryRepository;
    private final MySqlProductRepository productRepository;

    public InventoryServiceImpl(MySqlInventoryRepository inventoryRepository, MySqlProductRepository productRepository) {
        this.inventoryRepository = inventoryRepository;
        this.productRepository = productRepository;
    }

    @Override
    public Inventory create(Inventory inventory) {
        // 确保关联的 product 存在
        Product p = inventory.getProduct();
        if (p != null && p.getProductId() != null) {
            productRepository.findById(p.getProductId()).ifPresent(inventory::setProduct);
        }
        return inventoryRepository.save(inventory);
    }

    @Override
    public Optional<Inventory> getById(String productId) {
        return inventoryRepository.findById(productId);
    }

    @Override
    public List<Inventory> listAll() {
        return inventoryRepository.findAll();
    }

    @Override
    public Inventory update(String productId, Inventory inventory) {
        return inventoryRepository.findById(productId).map(existing -> {
            existing.setStockQuantity(inventory.getStockQuantity());
            return inventoryRepository.save(existing);
        }).orElseThrow(() -> new RuntimeException("Inventory not found"));
    }

    @Override
    public void delete(String productId) {
        inventoryRepository.deleteById(productId);
    }
}

