package dev.spendlens.ingest;

import java.security.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

public class Fingerprinter {
    private final Map<String,Integer> occurrences = new HashMap<>();

    public String next(UUID user, CsvParser.Row row) {
        String description = row.description().toUpperCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        String tuple = user + "|" + row.date() + "|" + row.direction() + "|" + row.amountPaise()
                + "|" + description + "|" + Objects.toString(row.balancePaise(), "");
        int index = occurrences.merge(tuple, 1, Integer::sum);
        return sha256((tuple + "|" + index).getBytes(StandardCharsets.UTF_8));
    }

    public static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
