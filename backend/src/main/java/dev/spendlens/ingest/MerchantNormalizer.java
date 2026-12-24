package dev.spendlens.ingest;

import java.util.*;
import java.util.regex.Pattern;

public final class MerchantNormalizer {
    private static final Pattern NOISE = Pattern.compile(
            "\\b(?:\\d{6,}|\\d*[X*]{2,}\\d+|\\d+[X*]{2,})\\b|@[A-Z0-9.]+");
    private static final Pattern SPLIT = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Set<String> CHANNELS = Set.of("UPI","IMPS","NEFT","RTGS","POS","ACH","ATM");

    private MerchantNormalizer() {}

    public static String normalizeMerchant(String description) {
        String text = NOISE.matcher(description.toUpperCase(Locale.ROOT)).replaceAll(" ");
        int star = text.indexOf('*');
        if (star >= 0) text = text.substring(0, star);
        var words = new LinkedHashSet<String>();
        boolean atm = false;
        for (String token : SPLIT.split(text)) {
            if (token.isEmpty()) continue;
            if (words.isEmpty() && CHANNELS.contains(token)) {
                atm |= token.equals("ATM");
                continue;
            }
            if (atm && words.isEmpty() && (token.equals("WDL") || token.equals("WITHDRAWAL")))
                return "ATM WITHDRAWAL";
            words.add(token);
            if (words.size() == 3) break;
        }
        return String.join(" ", words);
    }
}
