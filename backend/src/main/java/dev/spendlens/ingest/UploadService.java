package dev.spendlens.ingest;

import dev.spendlens.auth.CurrentUser;
import dev.spendlens.anomalies.AnomalyService;
import dev.spendlens.categorization.CategorizationService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import static org.springframework.http.HttpStatus.*;

@Service
public class UploadService {
    private final JdbcTemplate db;

    private final CategorizationService categories;

    private final AnomalyService anomalies;

    public UploadService(JdbcTemplate db, CategorizationService categories, AnomalyService anomalies) {
        this.anomalies = anomalies;
        this.categories = categories;
        this.db = db;
    }

    public record Summary(UUID id, String filename, int acceptedCount, int duplicateCount,
                          int rejectedCount, Instant createdAt, List<CsvParser.Rejection> rejectedRows) {}

    @Transactional
    public Summary ingest(String filename, byte[] data) {
        return get(store(CurrentUser.id(), filename, data, false));
    }

    @Transactional
    public void seedDemo(UUID user) {
        store(user, "six-months.csv", dev.spendlens.SyntheticStatementGenerator.sixMonths()
                .getBytes(StandardCharsets.UTF_8), true);
    }

    private UUID store(UUID user, String filename, byte[] data, boolean demo) {
        UUID upload = UUID.randomUUID();
        CsvParser.Result file;
        try {
            file = new CsvParser().parse(new String(data, StandardCharsets.UTF_8));
        } catch (CsvParser.TooManyRows e) {
            throw new ResponseStatusException(PAYLOAD_TOO_LARGE, "Maximum 20,000 rows");
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(UNPROCESSABLE_ENTITY, e.getMessage());
        }
        db.update("insert into uploads(id,user_id,filename,file_sha256) values(?,?,?,?)",
                upload, user, filename, Fingerprinter.sha256(data));
        db.batchUpdate("insert into rejected_rows(upload_id,row_number,raw_line,reason) values(?,?,?,?)",
                file.rejected(), 512, (ps, row) -> {
                    ps.setObject(1, upload);
                    ps.setInt(2, row.rowNumber());
                    ps.setString(3, row.rawLine());
                    ps.setString(4, row.reason());
                });
        insert(user, upload, file.rows());
        int accepted = db.queryForObject("select count(*) from transactions where user_id=? and upload_id=?",
                Integer.class, user, upload);
        db.update("update uploads set accepted_count=?,duplicate_count=?,rejected_count=? where id=? and user_id=?",
                accepted, file.rows().size()-accepted, file.rejected().size(), upload, user);
        if (accepted > 0) {
            categories.categorize(user, upload, demo);
            anomalies.detect(user, upload);
        }
        return upload;
    }

    private void insert(UUID user, UUID upload, List<CsvParser.Row> rows) {
        var hashes = new Fingerprinter();
        db.batchUpdate("""
                insert into transactions(user_id,upload_id,txn_date,description,normalized_merchant,
                    amount_paise,direction,balance_paise,fingerprint)
                values(?,?,?,?,?,?,?,?,?) on conflict(user_id,fingerprint) do nothing
                """, rows, 512, (ps, row) -> {
            ps.setObject(1, user);
            ps.setObject(2, upload);
            ps.setObject(3, row.date());
            ps.setString(4, CsvParser.redact(row.description()));
            ps.setString(5, MerchantNormalizer.normalizeMerchant(row.description()));
            ps.setLong(6, row.amountPaise());
            ps.setString(7, row.direction().name());
            ps.setObject(8, row.balancePaise(), java.sql.Types.BIGINT);
            ps.setString(9, hashes.next(user, row));
        });
    }

    public Summary get(UUID id) {
        var rejected = db.query("""
                select row_number, raw_line, reason from rejected_rows r join uploads u on u.id=r.upload_id
                where u.user_id=? and u.id=? order by row_number
                """, (rs,i) -> new CsvParser.Rejection(rs.getInt(1),rs.getString(2),rs.getString(3)),
                CurrentUser.id(), id);
        return summaries(id, rejected).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Upload not found"));
    }

    public List<Summary> list() {
        return summaries(null, List.of());
    }

    private List<Summary> summaries(UUID id, List<CsvParser.Rejection> rejected) {
        return db.query("""
                select id,filename,accepted_count,duplicate_count,rejected_count,created_at
                from uploads where user_id=? and id=coalesce(?,id) order by created_at desc
                """, (rs,i) -> new Summary(rs.getObject(1,UUID.class),rs.getString(2),rs.getInt(3),
                        rs.getInt(4),rs.getInt(5),rs.getTimestamp(6).toInstant(),rejected), CurrentUser.id(),id);
    }
}
