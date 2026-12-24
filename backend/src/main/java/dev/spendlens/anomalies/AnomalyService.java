package dev.spendlens.anomalies;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.util.UUID;

@Service
public class AnomalyService {
    private final JdbcTemplate db;

    public AnomalyService(JdbcTemplate db) {
        this.db = db;
    }

    public void detect(UUID user, UUID upload) {
        var entries = db.query("""
                select t.id,txn_date,normalized_merchant,amount_paise,direction='DEBIT',c.name,upload_id=?
                from transactions t join categories c on c.id=t.category_id
                where user_id=? order by txn_date,t.created_at,t.id
                """, (rs,i) -> new AnomalyDetector.Entry(rs.getObject(1,UUID.class),
                        rs.getObject(2,LocalDate.class),rs.getString(3),rs.getLong(4),rs.getBoolean(5),
                        rs.getString(6),rs.getBoolean(7)),upload,user);
        var flags = new AnomalyDetector().detect(entries);
        db.batchUpdate("""
                insert into anomalies(user_id,transaction_id,type,severity,reason)
                values(?,?,?,?,?) on conflict(transaction_id,type) do nothing
                """,flags,512,(ps,flag) -> {
            ps.setObject(1,user);
            ps.setObject(2,flag.transactionId());
            ps.setString(3,flag.type());
            ps.setString(4,flag.severity());
            ps.setString(5,flag.reason());
        });
    }
}
