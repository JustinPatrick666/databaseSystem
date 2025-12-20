package com.example.database.controller.auth;

import com.example.database.entity.User;
import com.example.database.repository.mysql.MySqlUserRepository;
import com.example.database.security.CustomUserDetails;
import com.example.database.security.JwtService;
import com.example.database.security.CustomUserDetailsService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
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
    private final CustomUserDetailsService userDetailsService;

    public AuthController(MySqlUserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService, CustomUserDetailsService userDetailsService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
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
}
