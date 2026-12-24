package dev.spendlens.categorization;

import java.math.BigDecimal;
import java.util.Optional;

public interface LlmCategorizer {
    record Prediction(String category, BigDecimal confidence) {}
    Optional<Prediction> predict(String merchant);
}
