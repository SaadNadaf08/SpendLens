package dev.spendlens.ingest;

import dev.spendlens.common.*;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

public class CsvParser {
    public enum Direction { DEBIT, CREDIT }
    public record Row(LocalDate date, String description, long amountPaise, Direction direction, Long balancePaise) {}
    public record Rejection(int rowNumber, String rawLine, String reason) {}
    public record Result(List<Row> rows, List<Rejection> rejected) {}
    public static class TooManyRows extends IllegalArgumentException {}
    private static final Pattern SUMMARY = Pattern.compile("(?i)^(grand total|total[s]?|summary|closing balance|statement summary|end of statement)\\b.*");
    private static final Pattern LONG_NUMBER = Pattern.compile("\\d{6,}");
    private static final Pattern ACCOUNT = Pattern.compile("(?i).*(account|a/c|acct|acc\\s*no).*");

    static String redact(String text) {
        return LONG_NUMBER.matcher(text).replaceAll("[redacted]");
    }

    public Result parse(String content) {
        var dates = new StatementDates();
        var rows = new ArrayList<Row>();
        var rejected = new ArrayList<Rejection>();
        Header header = null;
        int number = 0;
        for (String line : content.replace("\uFEFF","").split("\\R")) {
            number++;
            if (line.isBlank()) continue;
            List<String> values;
            try {
                values = fields(line);
            } catch (IllegalArgumentException e) {
                if (header != null) rejected.add(new Rejection(number, "[redacted]", e.getMessage()));
                continue;
            }
            if (header == null) {
                var candidate = new Header(values.stream().map(s -> s.toLowerCase(Locale.ROOT)).toList());
                if (candidate.valid()) header = candidate;
                continue;
            }
            if (SUMMARY.matcher(values.stream().filter(s -> !s.isBlank()).findFirst().orElse("")).matches()) continue;
            try {
                if (values.size() != header.names.size()) throw new IllegalArgumentException("Wrong column count");
                rows.add(header.read(values, dates));
            } catch (IllegalArgumentException e) {
                String raw = line.contains("\0") || header.sensitive || values.size() != header.names.size() ? "[redacted]" : redact(line);
                rejected.add(new Rejection(number, raw, e.getMessage()));
            }
            if (rows.size() + rejected.size() > 20000) throw new TooManyRows();
        }
        if (header == null) throw new IllegalArgumentException("Missing date, description or amount columns");
        if (rows.size() + rejected.size() > 20000) throw new TooManyRows();
        return new Result(rows, rejected);
    }

    static List<String> fields(String line) {
        var result = new ArrayList<String>();
        var cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"' && quoted && i+1 < line.length() && line.charAt(i+1) == '"') {
                cell.append('"');
                i++;
            } else if (c == '"') {
                quoted = !quoted;
            } else if (c == ',' && !quoted) {
                result.add(cell.toString().trim());
                cell.setLength(0);
            } else cell.append(c);
        }
        if (quoted) throw new IllegalArgumentException("Unclosed quote");
        result.add(cell.toString().trim());
        return result;
    }

    private static class Header {
        final List<String> names;
        final int date, description, debit, credit, amount, type, balance;
        final boolean sensitive;

        Header(List<String> names) {
            this.names = names;
            date = find("date","txn date","transaction date","value date");
            description = find("narration","description","particulars","remarks");
            debit = find("debit","withdrawal","withdrawal amt","dr");
            credit = find("credit","deposit","deposit amt","cr");
            balance = find("balance","closing balance");
            amount = find("amount");
            type = find("type","dr/cr","debit/credit");
            sensitive = names.stream().anyMatch(s -> ACCOUNT.matcher(s).matches());
        }

        int find(String... aliases) {
            for (String alias : aliases) if (names.contains(alias)) return names.indexOf(alias);
            return -1;
        }

        boolean valid() {
            return date >= 0 && description >= 0 && (debit >= 0 && credit >= 0 || amount >= 0 && type >= 0);
        }

        Row read(List<String> values, StatementDates dates) {
            LocalDate day = dates.parse(values.get(date));
            String text = values.get(description);
            if (text.isEmpty() || text.contains("\0"))
                throw new IllegalArgumentException("Invalid description");
            if (text.length() > 600 && MerchantNormalizer.normalizeMerchant(text)
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 2400)
                throw new IllegalArgumentException("Merchant exceeds database index size");
            Direction direction;
            long paise;
            if (debit >= 0 && credit >= 0) {
                long dr = optional(values.get(debit));
                long cr = optional(values.get(credit));
                if ((dr == 0) == (cr == 0)) throw new IllegalArgumentException("Expected one debit or credit");
                paise = dr == 0 ? cr : dr;
                direction = dr == 0 ? Direction.CREDIT : Direction.DEBIT;
            } else {
                direction = switch (values.get(type).toLowerCase(Locale.ROOT)) {
                    case "dr", "debit" -> Direction.DEBIT;
                    case "cr", "credit" -> Direction.CREDIT;
                    default -> throw new IllegalArgumentException("Unknown transaction type");
                };
                paise = Money.amount(values.get(amount));
            }
            Long closing = balance < 0 || values.get(balance).isEmpty() ? null : Money.parse(values.get(balance));
            return new Row(day, text, paise, direction, closing);
        }

        long optional(String text) {
            if (text.isBlank()) return 0;
            long value = Money.parse(text);
            if (value == Long.MIN_VALUE) throw new IllegalArgumentException("Amount out of range");
            return Math.abs(value);
        }
    }
}
