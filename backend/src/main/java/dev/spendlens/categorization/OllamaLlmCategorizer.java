package dev.spendlens.categorization;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Component
@Profile("!test")
public class OllamaLlmCategorizer implements LlmCategorizer {
    private static final List<String> CATEGORIES = List.of(
            "Food & Dining",
            "Groceries",
            "Transport",
            "Shopping",
            "Bills & Utilities",
            "Subscriptions",
            "Rent",
            "Health",
            "Education",
            "Entertainment",
            "Travel",
            "Cash Withdrawal",
            "Transfers",
            "Salary & Income",
            "Investments",
            "Fees & Charges",
            "Uncategorized");
    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    private final String url;
    private final String model;

    public OllamaLlmCategorizer(@Value("${categorizer.llm.baseUrl}") String url,
                                @Value("${categorizer.llm.model}") String model) {
        this.url = url;
        this.model = model;
    }

    public Optional<Prediction> predict(String merchant) {
        try {
            String prompt = "Choose exactly one category from " + CATEGORIES
                    + ". Return only JSON {\"category\":\"name\",\"confidence\":0.9} with confidence between 0 and 1."
                    + " Merchant: " + merchant;
            String payload = json.writeValueAsString(Map.of("prompt",prompt,"model",model,"stream",false,"format","json"));
            var request = HttpRequest.newBuilder(URI.create(url + "/api/generate"))
                    .timeout(Duration.ofSeconds(5)).header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload)).build();
            var response = client.sendAsync(request,HttpResponse.BodyHandlers.ofString())
                    .orTimeout(5, TimeUnit.SECONDS).join();
            if (response.statusCode() != 200) return Optional.empty();
            var body = json.readTree(json.readTree(response.body()).path("response").asText());
            String category = body.path("category").asText();
            var score = body.path("confidence");
            if (!CATEGORIES.contains(category) || category.equals("Uncategorized") || !score.isNumber()
                    || !score.asText().matches("0(?:\\.\\d+)?|1(?:\\.0+)?")) return Optional.empty();
            return Optional.of(new Prediction(category,score.decimalValue()));
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }
}
