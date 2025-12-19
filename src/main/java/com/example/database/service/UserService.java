package com.example.database.service;

import com.example.database.entity.User;

import java.util.List;
import java.util.Optional;

public interface UserService {
    User create(User user);
    Optional<User> getById(String id);
    List<User> listAll();
    User update(String id, User user);
    void delete(String id);
}

