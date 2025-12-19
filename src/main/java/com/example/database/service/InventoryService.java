package com.example.database.service;

import com.example.database.entity.Inventory;

import java.util.List;
import java.util.Optional;

public interface InventoryService {
    Inventory create(Inventory inventory);
    Optional<Inventory> getById(String productId);
    List<Inventory> listAll();
    Inventory update(String productId, Inventory inventory);
    void delete(String productId);
}

