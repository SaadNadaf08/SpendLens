package dev.spendlens.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    private final JdbcTemplate db;
    private final BCryptPasswordEncoder passwords;
    private final Tokens tokens;

    AuthController(JdbcTemplate db, BCryptPasswordEncoder passwords, Tokens tokens) {
        this.db = db;
        this.passwords = passwords;
        this.tokens = tokens;
    }

    record Credentials(@NotBlank @Email String email, @NotBlank String password) {
        @AssertTrue(message="Password exceeds 72 bytes")
        public boolean isWithinLimit() {
            return password == null || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72;
        }

        String address() {
            return email.toLowerCase(Locale.ROOT);
        }
    }
    record Session(String token) {}

    @PostMapping("/register")
    Session register(@Valid @RequestBody Credentials data) {
        UUID id = UUID.randomUUID();
        int count = db.update("insert into users(id,email,password_hash) values(?,?,?) on conflict do nothing",
                id, data.address(), passwords.encode(data.password()));
        if (count == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        return new Session(tokens.issue(id));
    }

    @PostMapping("/login")
    Session login(@Valid @RequestBody Credentials data) {
        return db.query("select id,password_hash from users where email=?", rs -> {
            if (!rs.next() || !passwords.matches(data.password(), rs.getString(2)))
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
            return new Session(tokens.issue(rs.getObject(1, UUID.class)));
        }, data.address());
    }
}
