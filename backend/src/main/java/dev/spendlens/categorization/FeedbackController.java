package dev.spendlens.categorization;

import dev.spendlens.auth.CurrentUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api")
class FeedbackController {
    private final JdbcTemplate db;
    private final CategorizationService service;

    FeedbackController(JdbcTemplate db, CategorizationService service) {
        this.db = db;
        this.service = service;
    }

    record Change(int categoryId) {}

    @PatchMapping("/transactions/{id}/category")
    @Transactional
    @ResponseStatus(NO_CONTENT)
    void correct(@PathVariable UUID id, @RequestBody Change change) {
        UUID user = CurrentUser.id();
        String merchant = db.query("select normalized_merchant from transactions where user_id=? and id=?",
                (rs,i) -> rs.getString(1),user,id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,"Transaction not found"));
        if (merchant.isBlank()) throw new ResponseStatusException(BAD_REQUEST,"Missing merchant");
        int count = db.update("""
                insert into merchant_overrides(user_id,normalized_merchant,category_id)
                select ?,?,id from categories where id=?
                on conflict(user_id,normalized_merchant) do update set category_id=excluded.category_id
                """,user,merchant,change.categoryId());
        if (count == 0) throw new ResponseStatusException(BAD_REQUEST,"Unknown category");
        db.update("""
                update transactions set category_id=?,category_source='USER'
                where user_id=? and normalized_merchant=?
                """,change.categoryId(),user,merchant);
    }

    @PostMapping("/uploads/{id}/recategorize")
    @Transactional
    @ResponseStatus(NO_CONTENT)
    void retry(@PathVariable UUID id) {
        UUID user = CurrentUser.id();
        if (!db.queryForObject("select exists(select 1 from uploads where user_id=? and id=?)",Boolean.class,user,id))
            throw new ResponseStatusException(NOT_FOUND,"Upload not found");
        service.categorize(user,id);
    }
}
