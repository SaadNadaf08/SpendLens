package dev.spendlens.ingest;

import dev.spendlens.common.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import java.time.LocalDate;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class ParsingTest {
    @Test
    void exactMoney() {
        assertThat(Money.amount("₹1,23,456.78")).isEqualTo(12345678);
        assertThat(Money.parse("(10.50)")).isEqualTo(-1050);
        assertThat(Money.parse("50 Dr")).isEqualTo(-5000);
        assertThat(Money.parse("20 Cr")).isEqualTo(2000);
        assertThat(Money.amount("90071992547409.93")).isEqualTo(9007199254740993L);
    }

    @ParameterizedTest
    @ValueSource(strings={"", "0", "0.00", "1.000", "1,2", "1e4", "9999999999999999999"})
    void rejectsInvalidMoney(String raw) {
        assertThatIllegalArgumentException().isThrownBy(() -> Money.amount(raw));
    }

    @ParameterizedTest
    @ValueSource(strings={"01/02/2025","01-02-2025","01/02/25","2025-02-01","01 Feb 2025"})
    void dates(String raw) {
        var dates = new StatementDates();
        assertThat(dates.parse(raw)).isEqualTo(LocalDate.of(2025,2,1));
        assertThatIllegalArgumentException().isThrownBy(() -> dates.parse(raw.contains("/") ? "2025-02-01" : "01/02/25"));
    }

    @ParameterizedTest
    @CsvSource(delimiter='|', value={
        "UPI/SWIGGY*ORDER4482/98765|SWIGGY",
        "UPI-ZOMATO-ZOMATO@icici-123456789012|ZOMATO",
        "POS 4512XXXXXX1234 AMAZON PAY INDIA|AMAZON PAY INDIA",
        "ATM WDL 0012345 KOLHAPUR|ATM WITHDRAWAL",
        "atm withdrawal delhi|ATM WITHDRAWAL",
        "IMPS 123456 foo|FOO", "neft/foo@bank|FOO", "RTGS:acme|ACME", "ACH-emi|EMI",
        "pos-12345678-shop|SHOP", "UPI  hello   world|HELLO WORLD", "one two three four|ONE TWO THREE",
        "A a B B C|A B C", "UPI/A@paytm|A", "POS 1234****5678 Store|STORE",
        "UPI-BIG-BASKET|BIG BASKET", "upi/pos/shop|SHOP", "12345 shop|12345 SHOP",
        "SHOP*XYZ|SHOP", "AMAZON PAY*123|AMAZON PAY", "neft salary co|SALARY CO",
        "ACH Netflix IN|NETFLIX IN", "a.b.c.d|A B C", "UPI-MART@ok.hdfc|MART",
        "IMPS/1234567/alpha|ALPHA", "POS XXXX1234 alpha|ALPHA", "Cafe 24|CAFE 24",
        "ATM cash|CASH", "UPI/Rent/123456|RENT", "UPI:city&bus|CITY BUS"
    })
    void merchants(String raw, String expected) {
        assertThat(MerchantNormalizer.normalizeMerchant(raw)).isEqualTo(expected);
    }

    CsvParser.Result fixture(String name) throws Exception {
        try (var stream = getClass().getResourceAsStream("/csv/" + name + ".csv")) {
            return new CsvParser().parse(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    @Test
    void layouts() throws Exception {
        var a = fixture("a").rows();
        assertThat(a).hasSize(2);
        assertThat(a.getFirst().amountPaise()).isEqualTo(12345678);
        assertThat(a.getFirst().description()).isEqualTo("UPI/Shop, \"East\"");
        assertThat(a.getLast().direction()).isEqualTo(CsvParser.Direction.CREDIT);
        var b = fixture("b").rows();
        assertThat(b.getFirst().amountPaise()).isEqualTo(2500);
        assertThat(b.getLast().direction()).isEqualTo(CsvParser.Direction.CREDIT);
        var c = fixture("c");
        assertThat(c.rows()).hasSize(1);
        assertThat(c.rejected().getFirst().rawLine()).doesNotContain("12345678");
        var bad = fixture("malformed");
        assertThat(bad.rows()).hasSize(1);
        assertThat(bad.rejected()).extracting(CsvParser.Rejection::rowNumber).containsExactly(2,4,5,6,7);
        assertThatIllegalArgumentException().isThrownBy(() -> new CsvParser().parse("date,description"));
    }

    @Test
    void privacyAndLongMerchant() {
        String csv = "Date,Description,Dr,Cr\n2025-01-01," + "Z".repeat(2800)
                + ",10,\n2025-01-02,Account 123456789,0,";
        var file = new CsvParser().parse(csv);
        assertThat(file.rejected()).hasSize(2);
        assertThat(file.rejected().getLast().rawLine()).doesNotContain("123456789");
        assertThat(CsvParser.redact("A/C123456789")).doesNotContain("123456789");
    }

    @Test
    void fingerprints() throws Exception {
        var row = fixture("a").rows().getFirst();
        var user = UUID.randomUUID();
        var file = new Fingerprinter();
        String first = file.next(user,row);
        assertThat(first).hasSize(64).isEqualTo(new Fingerprinter().next(user,row));
        assertThat(file.next(user,row)).isNotEqualTo(first);
        assertThat(new Fingerprinter().next(UUID.randomUUID(),row)).isNotEqualTo(first);
    }
}
