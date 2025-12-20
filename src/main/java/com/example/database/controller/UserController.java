package com.example.database.controller;

import com.example.database.controller.dto.UserCreateRequest;
import com.example.database.controller.dto.UserUpdateRequest;
import com.example.database.entity.User;
import com.example.database.repository.mysql.MySqlUserRepository;
import com.example.database.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/mysql/users")
@Validated
public class UserController {

    private final UserService userService;
    private final MySqlUserRepository userRepository;

    public UserController(UserService userService, MySqlUserRepository userRepository) {
        this.userService = userService;
        this.userRepository = userRepository;
    }

    // 管理员创建用户（若需要开放注册，前端应调用 /api/auth/register）
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<User> create(@Valid @RequestBody UserCreateRequest req) {
        User u = new User();
        u.setUsername(req.getUsername());
        u.setEmail(req.getEmail());
        u.setPhone(req.getPhone());
        u.setPassword(req.getPassword());
        u.setRoles(req.getRoles());
        User created = userService.create(u);
        return ResponseEntity.created(URI.create("/api/mysql/users/" + created.getUserId())).body(created);
    }

    // 认证用户/管理员可以查看单个用户（你可按需调整为只有管理员或本人可查看）
    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<User> get(@PathVariable String id) {
        return userService.getById(id).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    // 管理员列出所有用户
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<User>> list() {
        return ResponseEntity.ok(userService.listAll());
    }

    // 管理员更新用户
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<User> update(@PathVariable String id, @Valid @RequestBody UserUpdateRequest req) {
        User u = new User();
        u.setUsername(req.getUsername());
        u.setEmail(req.getEmail());
        u.setPhone(req.getPhone());
        u.setPassword(req.getPassword());
        User updated = userService.update(id, u);
        return ResponseEntity.ok(updated);
    }

    // 管理员删除用户 (soft-delete)
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        userService.delete(id);
        return ResponseEntity.noContent().build();
    }

    // 当前登录用户查看自己信息
    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<User> me() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return ResponseEntity.status(401).build();
        String username = auth.getName();
        // find user by username or email using repository (includes disabled users)
        return userRepository.findByUsernameOrEmail(username, username).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    // 当前登录用户更新自己信息
    @PutMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<User> updateMe(@Valid @RequestBody UserUpdateRequest req) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return ResponseEntity.status(401).build();
        String username = auth.getName();
        return userRepository.findByUsernameOrEmail(username, username).map(existing -> {
            User update = new User();
            update.setUsername(req.getUsername());
            update.setEmail(req.getEmail());
            update.setPhone(req.getPhone());
            update.setPassword(req.getPassword());
            User updated = userService.update(existing.getUserId(), update);
            return ResponseEntity.ok(updated);
        }).orElse(ResponseEntity.notFound().build());
    }
}
