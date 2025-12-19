package com.example.database.repository.sqlserver;

import com.example.database.entity.Inventory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SqlServerInventoryRepository extends JpaRepository<Inventory, String> {
}

