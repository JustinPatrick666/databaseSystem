package com.example.database.service;

import com.example.database.entity.User;

import java.util.List;
import java.util.Optional;

public interface UserService {
    User create(User user);
    Optional<User> getById(String id);
    List<User> listAll();
    User update(String id, User user);
    void delete(String id); // soft-delete: mark enabled=false

    // explicit disable (same as delete) and enable
    void disable(String id);
    void enable(String id);
}
