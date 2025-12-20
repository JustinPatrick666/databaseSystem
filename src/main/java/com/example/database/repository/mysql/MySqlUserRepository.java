package com.example.database.repository.mysql;

import com.example.database.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MySqlUserRepository extends JpaRepository<User, String> {
    List<User> findByEnabledTrue();
    Optional<User> findByUsernameOrEmail(String username, String email);
}
