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

    public CategorizationPipeline() {
        var yaml = new YamlMapFactoryBean();
        yaml.setResources(new ClassPathResource("category-rules.yml"));
        yaml.getObject().forEach((category, words) -> {
            String alternatives = words.toString().replace(" ", "|");
            rules.put(Pattern.compile("\\b(" + alternatives + ")\\b", Pattern.CASE_INSENSITIVE), category);
        });
    }

    public Result classify(String merchant, String override) {
        if (override != null) return new Result(override,"USER");
        for (var rule : rules.entrySet()) {
            if (rule.getKey().matcher(merchant).find()) return new Result(rule.getValue(),"RULE");
        }
        return new Result("Uncategorized","NONE");
    }
}
