package edu.fast.crfms.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;

    public AuthController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder,
                         AuthenticationManager authenticationManager) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> register(@Valid @RequestBody Registration request) {
        try {
            jdbc.update("""
                    INSERT INTO app_user(name,email,mobile,password_hash,role,birth_date,cnic,license_expiry)
                    VALUES (?,?,?,?, 'CUSTOMER',?,?,?)
                    """, request.name().trim(), request.email().trim().toLowerCase(),
                    request.mobile().trim(), passwordEncoder.encode(request.password()),
                    parseDate(request.birthDate()), request.cnic(), parseDate(request.licenseExpiry()));
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        return Map.of("message", "Account created. You can now sign in.");
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginRequest request) {
        Authentication result = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email(), request.password()));
        return Map.of("message", "Login successful", "email", result.getName());
    }

    @GetMapping("/me")
    public Map<String, Object> me(@AuthenticationPrincipal UserDetails principal) {
        return jdbc.queryForMap("""
                SELECT id,name,email,mobile,role,birth_date,cnic,license_expiry,status,blacklisted
                FROM app_user WHERE LOWER(email)=LOWER(?)
                """, principal.getUsername());
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value);
        } catch (RuntimeException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dates must use YYYY-MM-DD format");
        }
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {}

    public record Registration(
            @NotBlank String name,
            @NotBlank @Email String email,
            @NotBlank String mobile,
            @NotBlank @Pattern(regexp = ".{8,}", message = "Password must be at least 8 characters") String password,
            String birthDate,
            String cnic,
            String licenseExpiry) {}
}
