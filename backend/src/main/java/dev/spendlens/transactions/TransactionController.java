package dev.spendlens.transactions;

import dev.spendlens.auth.CurrentUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;

@RestController
@RequestMapping("/api")
class TransactionController {
    private final JdbcTemplate db;

    TransactionController(JdbcTemplate db) {
        this.db = db;
    }

    record Category(int id, String name) {}
    record Transaction(UUID id, LocalDate date, String description, String normalizedMerchant,
                       long amountPaise, String direction, Long balancePaise, int categoryId, String categorySource) {}

    @GetMapping("/categories")
    List<Category> categories() {
        return db.query("select id,name from categories order by id", (rs,i) -> new Category(rs.getInt(1),rs.getString(2)));
    }

    @GetMapping("/transactions")
    List<Transaction> transactions(@RequestParam(required=false) YearMonth month,
            @RequestParam(required=false) Integer categoryId, @RequestParam(defaultValue="") String q,
            @RequestParam(defaultValue="0") @Min(0) int page, @RequestParam(defaultValue="25") @Min(1) int size) {
        return db.query("""
                select id,txn_date,description,normalized_merchant,amount_paise,direction,balance_paise,category_id,category_source
                from transactions where user_id=? and category_id=coalesce(?,category_id)
                and txn_date between coalesce(?,txn_date) and coalesce(?,txn_date)
                and strpos(lower(description),lower(?))>0
                order by txn_date desc,id limit ? offset ?
                """, (rs,i) -> new Transaction(rs.getObject(1,UUID.class),rs.getObject(2,LocalDate.class),
                        rs.getString(3),rs.getString(4),rs.getLong(5),rs.getString(6),rs.getObject(7,Long.class),
                        rs.getInt(8),rs.getString(9)),CurrentUser.id(),categoryId,
                month==null ? null : month.atDay(1), month==null ? null : month.atEndOfMonth(),q,size,(long)page*size);
    }
}
