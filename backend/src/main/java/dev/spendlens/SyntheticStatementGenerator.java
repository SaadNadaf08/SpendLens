package dev.spendlens;

import java.io.IOException;
import java.nio.file.*;
import java.time.*;
import java.util.Random;

public class SyntheticStatementGenerator {
    private static final String HEADER = "Date,Description,Debit,Credit\n";

    public static String sixMonths() {
        var random = new Random(42);
        var csv = new StringBuilder(HEADER);
        for (int month = 1; month <= 6; month++) {
            var period = YearMonth.of(2025, month);
            csv.append(period.atDay(1)).append(",NEFT Salary,,80000\n");
            csv.append(period.atDay(2)).append(",Rent,15000,\n");
            csv.append(period.atDay(4)).append(",Netflix,499,\n");
            csv.append(period.atDay(5)).append(",Spotify,119,\n");
            for (int i=1; i<=period.lengthOfMonth(); i++) {
                var day = period.atDay(i);
                csv.append(day).append(",UPI Swiggy,").append(150+random.nextInt(100)).append('.').append(10+i).append(",\n");
                csv.append(day).append(",Uber,").append(70+random.nextInt(50)).append('.').append(10+i).append(",\n");
            }
        }
        return csv.append("""
                2025-06-26,Swiggy,215,
                2025-06-26,Swiggy,215,
                2025-06-27,Uber,1600,
                2025-06-28,New Outlet,6000,
                invalid,Shop,5,
                2025-06-30,Shop,0,
                2025-06-30,Shop,1.234,
                """).toString();
    }

    static String bulk(int size) {
        var csv = new StringBuilder(HEADER);
        for (int i=0; i<size; i++)
            csv.append("2025-05-01,UPI Swiggy Ref ").append(100000+i).append(',').append(i+1).append(",\n");
        return csv.toString();
    }

    public static void main(String[] args) throws IOException {
        Files.writeString(Path.of("../sample-data/six-months.csv"), sixMonths());
    }
}
