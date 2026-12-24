package dev.spendlens.categorization;

import dev.spendlens.ingest.MerchantNormalizer;
import org.junit.jupiter.api.Test;
import java.math.*;
import java.nio.file.*;
import java.util.*;
import static org.mockito.Mockito.mock;
import org.junit.jupiter.api.Tag;
import java.util.function.Function;
import static org.assertj.core.api.Assertions.*;

class CategorizationEvalTest {
    @Test
    void rulesOnly() throws Exception {
        var pipeline = new CategorizationPipeline(mock(CategoryCache.class),new FakeLlmCategorizer(),false).new Upload();
        evaluate(key -> pipeline.classify(key,null).category());
    }

    @Test
    @Tag("llm")
    void withOllama() throws Exception {
        var ollama = new OllamaLlmCategorizer(System.getProperty("categorizer.llm.baseUrl","http://localhost:11434"),
                System.getProperty("categorizer.llm.model","llama3.2:1b"));
        var session = new CategorizationPipeline(mock(CategoryCache.class),ollama,true).new Upload();
        evaluate(key -> session.classify(key,null).category());
    }

    void evaluate(Function<String,String> classify) throws Exception {
        var rows = Files.readAllLines(Path.of("../sample-data/labeled-transactions.csv"));
        rows.removeFirst();
        assertThat(rows.size()).isGreaterThanOrEqualTo(200);
        Map<String,int[]> counts = new TreeMap<>();
        int correct = 0;
        for (String row : rows) {
            int split = row.lastIndexOf(',');
            String merchant = MerchantNormalizer.normalizeMerchant(row.substring(0, split));
            String expected = row.substring(split+1);
            var tally = counts.computeIfAbsent(expected, k -> new int[2]);
            tally[1]++;
            if (expected.equals(classify.apply(merchant))) {
                correct++;
                tally[0]++;
            }
        }
        counts.forEach((name,n) -> System.out.println(name + " " + n[0] + "/" + n[1]));
        var accuracy = BigDecimal.valueOf(correct).divide(BigDecimal.valueOf(rows.size()),6,RoundingMode.DOWN);
        System.out.println("Overall accuracy " + accuracy + " (" + correct + "/" + rows.size() + ")");
        assertThat(accuracy).isGreaterThanOrEqualTo(new BigDecimal(System.getProperty("accuracy.threshold","0.70")));
    }

    @Test
    void precedenceAndWordBoundaries() {
        var pipeline = new CategorizationPipeline(mock(CategoryCache.class),new FakeLlmCategorizer(),false).new Upload();
        assertThat(pipeline.classify("UBER","Travel")).isEqualTo(new CategorizationPipeline.Result("Travel","USER"));
        assertThat(pipeline.classify("UBER INDIA",null)).isEqualTo(new CategorizationPipeline.Result("Transport","RULE"));
        assertThat(pipeline.classify("UBERLAND",null)).isEqualTo(new CategorizationPipeline.Result("Uncategorized","NONE"));
    }
}
