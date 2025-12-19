package com.example.database.repository.oracle;

import com.example.database.entity.Inventory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OracleInventoryRepository extends JpaRepository<Inventory, String> {
}

