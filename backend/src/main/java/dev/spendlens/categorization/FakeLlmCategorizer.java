package dev.spendlens.categorization;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.util.Optional;

@Component
@Profile("test")
public class FakeLlmCategorizer implements LlmCategorizer {
    public Optional<Prediction> predict(String merchant) {
        return Optional.of(new Prediction("Shopping", new BigDecimal("0.9")));
    }
}
