package com.example.database.controller.auth;

import com.example.database.entity.User;
import com.example.database.repository.mysql.MySqlUserRepository;
import com.example.database.security.JwtService;
import com.example.database.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final MySqlUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserService userService;

    public AuthController(MySqlUserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService, UserService userService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.userService = userService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@RequestBody LoginRequest req) {
        // find user by username or email
        User user = userRepository.findAll().stream()
                .filter(u -> u.getUsername().equals(req.getUsername()) || u.getEmail().equals(req.getUsername()))
                .findFirst().orElse(null);
        if (user == null) {
            return ResponseEntity.status(401).build();
        }
        if (!passwordEncoder.matches(req.getPassword(), user.getPassword())) {
            return ResponseEntity.status(401).build();
        }

        List<String> roles = user.getRoles() == null ? List.of() : List.of(user.getRoles().split(","));
        String token = jwtService.generateToken(user.getUsername(), roles.stream().map(String::trim).collect(Collectors.toList()));
        return ResponseEntity.ok(new LoginResponse(token, user.getUsername(), roles));
    }

    @PostMapping("/register")
    public ResponseEntity<LoginResponse> register(@RequestBody RegisterRequest req) {
        // check uniqueness
        boolean exists = userRepository.findAll().stream().anyMatch(u -> u.getUsername().equals(req.getUsername()) || u.getEmail().equals(req.getEmail()));
        if (exists) {
            return ResponseEntity.status(409).build();
        }

        User newUser = new User();
        newUser.setUsername(req.getUsername());
        newUser.setEmail(req.getEmail());
        newUser.setPhone(req.getPhone());
        newUser.setPassword(req.getPassword());
        // userService.create will encode password and set default role
        User created = userService.create(newUser);

        List<String> roles = created.getRoles() == null ? List.of() : List.of(created.getRoles().split(","));
        String token = jwtService.generateToken(created.getUsername(), roles.stream().map(String::trim).collect(Collectors.toList()));
        return ResponseEntity.ok(new LoginResponse(token, created.getUsername(), roles));
    }
}
