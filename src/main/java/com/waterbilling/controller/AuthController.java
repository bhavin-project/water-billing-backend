package com.waterbilling.controller;



import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.waterbilling.entity.User;
import com.waterbilling.repository.UserRepository;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/auth")
public class AuthController {

    @Autowired
    private UserRepository userRepository;

   

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> request) {
        String username = request.get("username");
        String password = request.get("password");

        if (username == null || password == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Username and password are required"));
        }

        // Query PostgreSQL database for user
        Optional<User> userOpt = userRepository.findByUsername(username.trim());

        if (userOpt.isPresent()) {
            User u = userOpt.get();
            
            // Validate active user and password
            if (u.isActive() && u.getPassword().equals(password.trim())) {
                return ResponseEntity.ok(Map.of(
                        "id", u.getId(),
                        "username", u.getUsername(),
                        "name", u.getName(),
                        "role", u.getRole(),
                        "token", "token-" + u.getUsername() + "-" + System.currentTimeMillis()
                ));
            }
        }

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("message", "Invalid username or password"));
    }

    
}
