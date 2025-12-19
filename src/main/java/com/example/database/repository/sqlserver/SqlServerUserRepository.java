package com.example.database.repository.sqlserver;

import com.example.database.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SqlServerUserRepository extends JpaRepository<User, String> {
}

