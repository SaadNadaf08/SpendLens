package dev.spendlens.common;

import java.math.BigDecimal;
import java.util.regex.Pattern;

public final class Money {
    private static final Pattern NUMBER = Pattern.compile(
            "[+-]?(?:\\d+|\\d{1,2}(?:,\\d{2})*,\\d{3}|\\d{1,3}(?:,\\d{3})+)(?:\\.\\d{1,2})?");

    private Money() {}

    public static long amount(String raw) {
        long value = parse(raw);
        if (value == 0 || value == Long.MIN_VALUE) throw new IllegalArgumentException("Invalid transaction amount");
        return Math.abs(value);
    }

    public static long parse(String raw) {
        String s = raw.trim().replaceFirst("^₹\\s*", "");
        boolean negative = s.endsWith("Dr") || s.endsWith("DR") || s.endsWith("dr");
        s = s.replaceFirst("(?i)\\s*(dr|cr)$", "");
        if (s.startsWith("(") && s.endsWith(")")) {
            negative = true;
            s = s.substring(1, s.length()-1).trim().replaceFirst("^₹\\s*", "");
        }
        if (!NUMBER.matcher(s).matches()) throw new IllegalArgumentException("Invalid amount or precision");
        try {
            var value = new BigDecimal(s.replace(",", "")).movePointRight(2);
            return (negative ? value.abs().negate() : value).longValueExact();
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("Amount out of range");
        }
    }
}
