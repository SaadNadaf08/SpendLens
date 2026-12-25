package dev.spendlens.auth;

import dev.spendlens.ingest.UploadService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
class DemoController {
    static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private final JdbcTemplate db;
    private final UploadService uploads;
    private final Tokens tokens;

    DemoController(JdbcTemplate db, UploadService uploads, Tokens tokens) {
        this.db = db;
        this.uploads = uploads;
        this.tokens = tokens;
    }

    @PostMapping("/api/auth/demo")
    @Transactional
    AuthController.Session start() {
        // The internal identifier cannot pass email validation on registration or login.
        int inserted = db.update("""
                insert into users(id,email,password_hash) values (?, 'synthetic-demo', '!')
                on conflict(id) do nothing
                """, ID);
        if (inserted == 1) uploads.seedDemo(ID);
        return new AuthController.Session(tokens.issue(ID));
    }
}
