package com.example.database.repository.mysql;

import com.example.database.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MySqlUserRepository extends JpaRepository<User, String> {
}
