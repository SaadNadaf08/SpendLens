package dev.spendlens.anomalies;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class AnomalyDetector {
    public record Entry(UUID id, LocalDate day, String merchant, long amount, boolean debit, String category, boolean fresh) {}
    public record Flag(UUID transactionId, String type, String severity, String reason) {}
    private record Charge(String merchant, long amount) {}
    private final Map<String,History> categories = new HashMap<>();
    private final History debits = new History();
    private final Map<Charge,LocalDate> last = new HashMap<>();
    private final Set<String> seen = new HashSet<>();

    // Input is ordered by statement date, upload time and ID. Compare amounts to prior dates only.
    public List<Flag> detect(List<Entry> entries) {
        var flags = new ArrayList<Flag>();
        int start = 0;
        while (start < entries.size()) {
            int end = start;
            LocalDate date = entries.get(start).day();
            while (end < entries.size() && entries.get(end).day().equals(date)) {
                inspect(entries.get(end++), flags);
            }
            for (Entry e : entries.subList(start,end)) {
                if (!e.debit()) continue;
                debits.add(e.amount());
                categories.computeIfAbsent(e.category(), k -> new History()).add(e.amount());
            }
            start = end;
        }
        return flags;
    }

    private void inspect(Entry e, List<Flag> flags) {
        boolean first = seen.add(e.merchant());
        if (e.fresh() && first && e.amount()>=200000 && !debits.values.isEmpty()
                && BigDecimal.valueOf(e.amount()).compareTo(debits.median().multiply(BigDecimal.valueOf(3)))>0) {
            flags.add(new Flag(e.id(),"NEW_MERCHANT_LARGE","HIGH",
                    e.amount()+" paise exceeds 3 times the prior debit median of "+debits.median()+" paise."));
        }
        if (!e.debit()) return;
        LocalDate previous = last.put(new Charge(e.merchant(),e.amount()),e.day());
        if (!e.fresh()) return;
        if (previous != null && !previous.isBefore(e.day().minusDays(1)) && !e.category().equals("Cash Withdrawal")) {
            flags.add(new Flag(e.id(),"POSSIBLE_DUPLICATE","MEDIUM",
                    "Another debit of "+e.amount()+" paise at this merchant on "+previous+" is within 1 day."));
        }
        var history = categories.get(e.category());
        if (e.amount()>=50000 && history!=null && history.values.size()>=8
                && BigDecimal.valueOf(e.amount()).compareTo(history.limit())>0) {
            flags.add(new Flag(e.id(),"LARGE_FOR_CATEGORY","HIGH",
                    e.amount()+" paise exceeds the category threshold of "+history.limit().toPlainString()
                            +" paise from "+history.values.size()+" earlier debits."));
        }
    }

    private static class History {
        final List<BigDecimal> values = new ArrayList<>();
        private BigDecimal median;
        private BigDecimal limit;

        void add(long amount) {
            values.add(BigDecimal.valueOf(amount));
            median = null;
            limit = null;
        }

        BigDecimal median() {
            if (median == null) median = middle(values);
            return median;
        }

        BigDecimal limit() {
            if (limit == null) {
                var center = median();
                var deviations = values.stream().map(x -> x.subtract(center).abs()).toList();
                limit = center.add(middle(deviations).multiply(new BigDecimal("4.4478")));
            }
            return limit;
        }

        private BigDecimal middle(List<BigDecimal> data) {
            var sorted = data.stream().sorted().toList();
            return sorted.get((data.size()-1)/2).add(sorted.get(data.size()/2)).divide(BigDecimal.TWO);
        }
    }
}
