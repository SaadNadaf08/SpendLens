package dev.spendlens.insights;

import dev.spendlens.auth.CurrentUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.constraints.Min;
import java.math.*;
import java.time.*;
import java.util.*;

@RestController
@RequestMapping("/api/insights")
class InsightsController {
    private static final String SPENDING = """
            from transactions t join categories c on t.category_id=c.id
            where user_id=? and txn_date between ? and ? and direction='DEBIT'
              and (? or c.name not in ('Transfers','Investments'))
            """;
    private final JdbcTemplate db;

    InsightsController(JdbcTemplate db) {
        this.db = db;
    }

    record Month(String month, long incomePaise, long spendPaise) {}
    record Category(String category, long spendPaise, BigDecimal percentage) {}
    record Merchant(String merchant, long spendPaise) {}

    @GetMapping("/monthly")
    List<Month> monthly(@RequestParam YearMonth from, @RequestParam YearMonth to,
                         @RequestParam(defaultValue="false") boolean includeTransfers) {
        return db.query("""
                select to_char(txn_date,'YYYY-MM'),
                sum(case when direction='CREDIT' then amount_paise else 0 end),
                sum(case when direction='DEBIT' and (? or c.name not in ('Transfers','Investments'))
                    then amount_paise else 0 end)
                from transactions t join categories c on c.id=t.category_id
                where user_id=? and txn_date between ? and ? group by 1 order by 1
                """, (rs,i) -> new Month(rs.getString(1),rs.getLong(2),rs.getLong(3)),
                includeTransfers,CurrentUser.id(),from.atDay(1),to.atEndOfMonth());
    }

    record Day(LocalDate date, long spendPaise) {}

    @GetMapping("/daily")
    List<Day> daily(@RequestParam YearMonth month,
                    @RequestParam(defaultValue="false") boolean includeTransfers) {
        return db.query("select txn_date,sum(amount_paise) " + SPENDING
                        + " group by txn_date order by txn_date",
                (rs,i) -> new Day(rs.getObject(1, LocalDate.class), rs.getLong(2)),
                CurrentUser.id(),month.atDay(1),month.atEndOfMonth(),includeTransfers);
    }

    @GetMapping("/categories")
    List<Category> categories(@RequestParam YearMonth month,
                              @RequestParam(defaultValue="false") boolean includeTransfers) {
        return db.query("select c.name,sum(amount_paise),sum(sum(amount_paise)) over() " + SPENDING
                        + " group by c.name order by 2 desc,1",
                (rs,i) -> new Category(rs.getString(1),rs.getLong(2),
                        rs.getBigDecimal(2).movePointRight(2).divide(rs.getBigDecimal(3),2,RoundingMode.HALF_UP)),
                CurrentUser.id(),month.atDay(1),month.atEndOfMonth(),includeTransfers);
    }

    @GetMapping("/top-merchants")
    List<Merchant> merchants(@RequestParam YearMonth month, @RequestParam(defaultValue="5") @Min(1) int limit,
                             @RequestParam(defaultValue="false") boolean includeTransfers) {
        return db.query("select normalized_merchant,sum(amount_paise) " + SPENDING
                        + " group by normalized_merchant order by 2 desc,1 limit ?",
                (rs,i) -> new Merchant(rs.getString(1),rs.getLong(2)),
                CurrentUser.id(),month.atDay(1),month.atEndOfMonth(),includeTransfers,limit);
    }

    @GetMapping("/recurring")
    List<RecurringDetector.Recurring> recurring() {
        var payments = db.query("""
                select normalized_merchant,txn_date,amount_paise from transactions
                where user_id=? and direction='DEBIT'
                """, (rs,i) -> new RecurringDetector.Payment(rs.getString(1),
                rs.getObject(2,LocalDate.class),rs.getLong(3)),CurrentUser.id());
        return new RecurringDetector().detect(payments);
    }
}
