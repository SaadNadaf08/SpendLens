package dev.spendlens.categorization;

import org.springframework.beans.factory.config.YamlMapFactoryBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import java.util.*;
import java.util.regex.Pattern;

@Component
public class CategorizationPipeline {
    public record Result(String category, String source) {}
    private final Map<Pattern,String> rules = new LinkedHashMap<>();

    private final CategoryCache cache;
    private final LlmCategorizer llm;
    private final boolean enabled;

    public CategorizationPipeline(CategoryCache cache, LlmCategorizer llm,
            @org.springframework.beans.factory.annotation.Value("${categorizer.llm.enabled}") boolean enabled) {
        this.cache = cache;
        this.llm = llm;
        this.enabled = enabled;
        var yaml = new YamlMapFactoryBean();
        yaml.setResources(new ClassPathResource("category-rules.yml"));
        yaml.getObject().forEach((category, words) -> {
            String alternatives = words.toString().replace(" ", "|");
            rules.put(Pattern.compile("\\b(" + alternatives + ")\\b", Pattern.CASE_INSENSITIVE), category);
        });
    }

    public class Upload {
        private final Map<String,Result> results = new HashMap<>();
        private int calls;

        public Result classify(String merchant, String override) {
            if (override != null) return new Result(override,"USER");
            return results.computeIfAbsent(merchant, this::lookup);
        }

        private Result lookup(String merchant) {
            Result rule = rulesOnly(merchant);
            if (!rule.source().equals("NONE") || merchant.isBlank()) return rule;
            var cached = cache.find(merchant);
            if (cached.isPresent()) return new Result(cached.get(),"LLM");
            if (!enabled || calls >= 50) return rule;
            calls++;
            try {
                var prediction = llm.predict(merchant);
                if (prediction.isPresent()) {
                    cache.save(merchant,prediction.get());
                    return new Result(prediction.get().category(),"LLM");
                }
            } catch (RuntimeException ignored) {
                // A failed prediction leaves this merchant eligible for retry.
            }
            return rule;
        }
    }

    Result rulesOnly(String merchant) {
        for (var rule : rules.entrySet()) {
            if (rule.getKey().matcher(merchant).find()) return new Result(rule.getValue(),"RULE");
        }
        return new Result("Uncategorized","NONE");
    }
}
