package dev.spendlens.categorization;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class CategorizationService {
    private final JdbcTemplate db;
    private final CategorizationPipeline pipeline;

    public CategorizationService(JdbcTemplate db, CategorizationPipeline pipeline) {
        this.db = db;
        this.pipeline = pipeline;
    }

    public void categorize(UUID user, UUID upload) {
        categorize(user, upload, false);
    }

    public void categorize(UUID user, UUID upload, boolean rulesOnly) {
        var merchants = db.query("""
                select distinct t.normalized_merchant, c.name
                from transactions t left join merchant_overrides o using(user_id,normalized_merchant)
                left join categories c on c.id=o.category_id
                where t.user_id=? and t.upload_id=? and t.category_source='NONE'
                order by t.normalized_merchant
                """, (rs,i) -> new Merchant(rs.getString(1),rs.getString(2)),user,upload);
        Map<CategorizationPipeline.Result,List<String>> groups = new LinkedHashMap<>();
        var session = pipeline.new Upload();
        for (var merchant : merchants) {
            var result = rulesOnly ? pipeline.rulesOnly(merchant.key()) : session.classify(merchant.key(), merchant.override());
            if (!result.source().equals("NONE"))
                groups.computeIfAbsent(result, ignored -> new ArrayList<>()).add(merchant.key());
        }
        groups.forEach((result, keys) -> db.update(connection -> {
            var ps = connection.prepareStatement("""
                    update transactions set category_id=(select id from categories where name=?),category_source=?
                    where user_id=? and upload_id=? and normalized_merchant=any(?) and category_source='NONE'
                    """);
            ps.setString(1,result.category());
            ps.setString(2,result.source());
            ps.setObject(3,user);
            ps.setObject(4,upload);
            ps.setArray(5,connection.createArrayOf("text",keys.toArray()));
            return ps;
        }));
    }

    private record Merchant(String key, String override) {}
}
