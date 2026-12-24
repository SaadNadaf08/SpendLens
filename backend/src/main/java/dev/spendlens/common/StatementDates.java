package dev.spendlens.common;

import java.time.LocalDate;
import java.time.format.*;
import java.util.*;

public class StatementDates {
    private static final List<DateTimeFormatter> FORMATS = List.of(
            "dd/MM/uuuu", "dd-MM-uuuu", "dd/MM/uu", "uuuu-MM-dd", "dd MMM uuuu")
            .stream().map(pattern -> new DateTimeFormatterBuilder().parseCaseInsensitive()
                    .appendPattern(pattern).toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT))
            .toList();
    private DateTimeFormatter format;

    public LocalDate parse(String text) {
        for (var candidate : format == null ? FORMATS : List.of(format)) {
            try {
                var date = LocalDate.parse(text, candidate);
                if (date.getYear() < 1) break;
                format = candidate;
                return date;
            } catch (DateTimeParseException ignored) {
                // Try another format only before the first valid date.
            }
        }
        throw new IllegalArgumentException("Invalid date or inconsistent date format");
    }
}
