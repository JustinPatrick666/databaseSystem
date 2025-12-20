package com.example.database.service.impl;

import com.example.database.entity.User;
import com.example.database.repository.mysql.MySqlUserRepository;
import com.example.database.service.IdGeneratorService;
import com.example.database.service.UserService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional("mysqlTransactionManager")
public class UserServiceImpl implements UserService {

    private final MySqlUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final IdGeneratorService idGeneratorService;

    public UserServiceImpl(MySqlUserRepository userRepository, PasswordEncoder passwordEncoder, IdGeneratorService idGeneratorService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.idGeneratorService = idGeneratorService;
    }

    @Override
    public User create(User user) {
        if (user.getPassword() == null || user.getPassword().isBlank()) {
            throw new IllegalArgumentException("Password is required");
        }
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        if (user.getRoles() == null || user.getRoles().isBlank()) {
            user.setRoles("ROLE_USER");
        }
        if (user.getUserId() == null || user.getUserId().isBlank()) {
            user.setUserId(idGeneratorService.generateUserId());
        }
        return userRepository.save(user);
    }

    @Override
    public Optional<User> getById(String id) {
        return userRepository.findById(id);
    }

    @Override
    public List<User> listAll() {
        // return only enabled users for listing
        return userRepository.findByEnabledTrue();
    }

    @Override
    public User update(String id, User user) {
        return userRepository.findById(id).map(existing -> {
            existing.setUsername(user.getUsername());
            existing.setEmail(user.getEmail());
            existing.setPhone(user.getPhone());
            if (user.getPassword() != null && !user.getPassword().isBlank()) {
                existing.setPassword(passwordEncoder.encode(user.getPassword()));
            }
            return userRepository.save(existing);
        }).orElseThrow(() -> new RuntimeException("User not found"));
    }

    @Override
    public void delete(String id) {
        // soft delete: disable user
        disable(id);
    }

    @Override
    public void disable(String id) {
        userRepository.findById(id).ifPresent(u -> {
            u.setEnabled(false);
            userRepository.save(u);
        });
    }

    @Override
    public void enable(String id) {
        userRepository.findById(id).ifPresent(u -> {
            u.setEnabled(true);
            userRepository.save(u);
        });
    }
}
