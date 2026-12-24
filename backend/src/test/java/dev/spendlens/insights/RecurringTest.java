package dev.spendlens.insights;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.time.LocalDate;
import static org.assertj.core.api.Assertions.assertThat;

class RecurringTest {
    private RecurringDetector.Payment payment(int day, long amount) {
        return new RecurringDetector.Payment("ABC",LocalDate.of(2025,1,1).plusDays(day),amount);
    }

    @Test
    void intervalsAndAmounts() {
        var detector = new RecurringDetector();
        var first = payment(0,100);
        var second = payment(26,90);
        assertThat(detector.detect(List.of(payment(61,110),second,first))).singleElement()
                .extracting(RecurringDetector.Recurring::typicalAmountPaise).isEqualTo(100L);
        assertThat(detector.detect(List.of(first,second,payment(62,100)))).isEmpty();
        assertThat(detector.detect(List.of(first,second,payment(61,111)))).isEmpty();
        assertThat(detector.detect(List.of(first,second))).isEmpty();
        assertThat(detector.detect(List.of(first,payment(25,100),payment(55,100)))).isEmpty();
    }
}
