package com.example.database.repository.mysql;

import com.example.database.entity.Inventory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MySqlInventoryRepository extends JpaRepository<Inventory, String> {
}
