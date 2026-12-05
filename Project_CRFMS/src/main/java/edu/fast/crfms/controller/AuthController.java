package edu.fast.crfms.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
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
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Map<String, Object> login(@Valid @RequestBody LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        List<Map<String, Object>> accounts = jdbc.queryForList("""
                SELECT failed_login_attempts,locked_until FROM app_user
                WHERE LOWER(email)=LOWER(?) FOR UPDATE
                """, email);
        if (accounts.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Email or password is incorrect");
        }
        Map<String, Object> account = accounts.get(0);
        LocalDateTime now = LocalDateTime.now();
        Object lockValue = account.get("locked_until");
        LocalDateTime lockedUntil = lockValue instanceof Timestamp timestamp ? timestamp.toLocalDateTime() : null;
        if (lockedUntil != null && lockedUntil.isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.LOCKED, "Too many failed sign-in attempts. Try again in 15 minutes.");
        }
        int failures = lockedUntil == null ? ((Number) account.get("failed_login_attempts")).intValue() : 0;
        if (lockedUntil != null) {
            jdbc.update("UPDATE app_user SET failed_login_attempts=0,locked_until=NULL WHERE LOWER(email)=LOWER(?)",
                    email);
        }
        Authentication result;
        try {
            result = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.password()));
        } catch (BadCredentialsException exception) {
            int updatedFailures = failures + 1;
            Timestamp lock = updatedFailures >= 5 ? Timestamp.valueOf(now.plusMinutes(15)) : null;
            jdbc.update("UPDATE app_user SET failed_login_attempts=?,locked_until=? WHERE LOWER(email)=LOWER(?)",
                    updatedFailures, lock, email);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Email or password is incorrect");
        } catch (AuthenticationException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "This account cannot sign in");
        }
        jdbc.update("UPDATE app_user SET failed_login_attempts=0,locked_until=NULL WHERE LOWER(email)=LOWER(?)",
                email);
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
