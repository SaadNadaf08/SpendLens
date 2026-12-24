package dev.spendlens.anomalies;

import dev.spendlens.auth.CurrentUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/anomalies")
class AnomalyController {
    private final JdbcTemplate db;

    AnomalyController(JdbcTemplate db) {
        this.db = db;
    }

    record Anomaly(UUID id, UUID transactionId, String merchant, String type, String severity, String reason, boolean dismissed) {}

    @GetMapping
    List<Anomaly> list(@RequestParam(defaultValue="false") boolean dismissed) {
        return db.query("""
                select a.id,transaction_id,normalized_merchant,type,severity,reason,dismissed
                from anomalies a join transactions t on t.id=a.transaction_id and t.user_id=a.user_id
                where a.user_id=? and dismissed=? order by txn_date desc,a.id
                """, (rs,i) -> new Anomaly(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getString(3),
                rs.getString(4),rs.getString(5),rs.getString(6),rs.getBoolean(7)),CurrentUser.id(),dismissed);
    }

    @PostMapping("/{id}/dismiss")
    @ResponseStatus(NO_CONTENT)
    void dismiss(@PathVariable UUID id) {
        if (db.update("update anomalies set dismissed=true where user_id=? and id=?",CurrentUser.id(),id)==0)
            throw new ResponseStatusException(NOT_FOUND,"Anomaly not found");
    }
}
