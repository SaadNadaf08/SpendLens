package dev.spendlens.assistant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import java.util.Locale;

@RestController
class AssistantController {
    enum Topic { SPENDING, INCOME, CATEGORY, MERCHANT, PEAK_DAY, COMPARISON, RECURRING, UNKNOWN }
    record Question(@NotBlank @Size(max=240) String question) {}
    record Answer(Topic topic, String source) {}

    private final QuestionClassifier classifier;

    AssistantController(QuestionClassifier classifier) {
        this.classifier = classifier;
    }

    @PostMapping("/api/assistant")
    Answer ask(@Valid @RequestBody Question input) {
        String text = input.question().trim();
        String lower = text.toLowerCase(Locale.ROOT);
        Topic rule = match(lower);
        if (lower.matches(".*\\b(should|advise|advice|recommend|forecast|predict|buy|sell|invest)\\b.*")
                || (rule == Topic.UNKNOWN && !lower.matches(".*(money|paid|pay|cost|purchas|cash|financ|budget|outgo|bill|inflow|outflow|deposits|charges|transactions).*")))
            return new Answer(Topic.UNKNOWN,"RULE");
        Topic model = classifier.classify(text);
        // Explicit terms take precedence when a small model misreads a question.
        if (model != Topic.UNKNOWN && (model == rule || rule == Topic.UNKNOWN))
            return new Answer(model, "OLLAMA");
        return new Answer(rule, "RULE");
    }

    private Topic match(String text) {
        if (text.matches(".*(compare|change|previous|last month|increase|decrease|difference).*")) return Topic.COMPARISON;
        if (text.matches(".*(recurr|regular payments|monthly payments|subscriptions).*")) return Topic.RECURRING;
        if (text.matches(".*(\\bday\\b|\\bdate\\b|busiest).*")) return Topic.PEAK_DAY;
        if (text.matches(".*(merchant|vendor|store|shop did).*")) return Topic.MERCHANT;
        if (text.matches(".*(income|salary|earn|received|credits|money in).*")) return Topic.INCOME;
        if (text.matches(".*(categor|breakdown|where did|most on).*")) return Topic.CATEGORY;
        if (text.matches(".*(spend|spent|expenses|debits|money out).*")) return Topic.SPENDING;
        return Topic.UNKNOWN;
    }
}
