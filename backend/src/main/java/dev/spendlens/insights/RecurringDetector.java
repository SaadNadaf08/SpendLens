package dev.spendlens.insights;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.math.*;

public class RecurringDetector {
    public record Payment(String merchant, LocalDate date, long amountPaise) {}
    public record Recurring(String merchant, long typicalAmountPaise, LocalDate lastDate, LocalDate nextDueDate) {}

    public List<Recurring> detect(List<Payment> payments) {
        Map<String,List<Payment>> groups = new TreeMap<>();
        for (Payment p : payments) {
            if (!p.merchant().isBlank()) groups.computeIfAbsent(p.merchant(),k -> new ArrayList<>()).add(p);
        }
        var results = new ArrayList<Recurring>();
        for (var group : groups.values()) {
            if (group.size()<3) continue;
            group.sort(Comparator.comparing(Payment::date));
            if (!monthly(group)) continue;
            var amounts = group.stream().map(p -> BigDecimal.valueOf(p.amountPaise())).sorted().toList();
            var median = amounts.get((amounts.size()-1)/2).add(amounts.get(amounts.size()/2)).divide(BigDecimal.TWO);
            if (amounts.stream().anyMatch(a -> a.subtract(median).abs().movePointRight(1).compareTo(median)>0)) continue;
            var last = group.getLast();
            results.add(new Recurring(last.merchant(),median.setScale(0,RoundingMode.HALF_UP).longValueExact(),
                    last.date(),last.date().plusMonths(1)));
        }
        return results;
    }

    private boolean monthly(List<Payment> group) {
        int consecutive = 0;
        for (int i=1; i<group.size(); i++) {
            long gap = ChronoUnit.DAYS.between(group.get(i-1).date(),group.get(i).date());
            consecutive = gap>=26 && gap<=35 ? consecutive+1 : 0;
            if (consecutive>=2) return true;
        }
        return false;
    }
}
