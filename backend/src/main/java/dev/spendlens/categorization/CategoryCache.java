package dev.spendlens.categorization;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public class CategoryCache {
    private final JdbcTemplate db;

    public CategoryCache(JdbcTemplate db) {
        this.db = db;
    }

    Optional<String> find(String merchant) {
        return db.query("""
                select name from llm_category_cache l join categories c on c.id=l.category_id
                where normalized_merchant=?
                """, (rs,i) -> rs.getString(1),merchant).stream().findFirst();
    }

    void save(String merchant, LlmCategorizer.Prediction result) {
        db.update("""
                insert into llm_category_cache(normalized_merchant,category_id,confidence)
                select ?,id,? from categories where name=? on conflict do nothing
                """,merchant,result.confidence(),result.category());
    }
}
