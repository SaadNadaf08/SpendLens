package dev.spendlens.categorization;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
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
    private static final String PROMPT = """
            Classify the merchant by what it sells. Choose from: %s. Return JSON only with category and confidence (0 to 1).
            Merchant: Subway Sandwiches
            {"category":"Food & Dining","confidence":0.95}
            Merchant: Zara Clothing
            {"category":"Shopping","confidence":0.95}
            Merchant: Delta Airlines
            {"category":"Travel","confidence":0.95}
            Merchant: %s
            """;
    private static final Map<String,Object> FORMAT = Map.of(
            "type", "object",
            "properties", Map.of(
                    "category", Map.of("type", "string", "enum", CATEGORIES),
                    "confidence", Map.of("type", "number", "minimum", 0, "maximum", 1)),
            "required", List.of("category", "confidence"),
            "additionalProperties", false);
    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    private final String url;
    private final String model;

    public OllamaLlmCategorizer(@Value("${categorizer.llm.baseUrl}") String url,
                                @Value("${categorizer.llm.model}") String model) {
        this.url = url;
        this.model = model;
    }

    private HttpRequest request(String merchant) throws java.io.IOException {
        var payload = new HashMap<String,Object>();
        payload.put("model", model);
        payload.put("stream", false);
        payload.put("keep_alive", "30m");
        boolean loadOnly = merchant == null;
        payload.put("options", Map.of("temperature", 0, "num_ctx", 512,
                "num_predict", "".equals(merchant) ? 1 : 32, "num_thread", 2));
        if (!loadOnly) {
            payload.put("prompt", PROMPT.formatted(String.join(", ", CATEGORIES), merchant));
            payload.put("format", FORMAT);
        }
        return HttpRequest.newBuilder(URI.create(url + "/api/generate"))
                .timeout(loadOnly ? Duration.ofMinutes(3) : Duration.ofSeconds(5)).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload))).build();
    }

    @EventListener
    public void preload(ApplicationReadyEvent event) {
        var environment = event.getApplicationContext().getEnvironment();
        if (!environment.getProperty("categorizer.llm.enabled", Boolean.class, false)) return;
        Thread.startVirtualThread(() -> {
            try {
                warmUp();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (java.io.IOException | IllegalArgumentException ignored) {
                // An unavailable model must never prevent startup.
            }
        });
    }

    void warmUp() throws java.io.IOException, InterruptedException {
        // Load without generating, then prime only the common prefix, never a real merchant.
        for (String input : new String[]{null, ""}) {
            var response = client.send(request(input), HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() / 100 != 2)
                throw new java.io.IOException("Ollama warm-up returned " + response.statusCode());
        }
    }

    public Optional<Prediction> predict(String merchant) {
        try {
            return predictChecked(merchant);
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    // Live evaluation must distinguish failed requests from a valid Uncategorized answer.
    Optional<Prediction> predictChecked(String merchant) throws java.io.IOException {
        var request = request(merchant);
        var response = client.sendAsync(request,HttpResponse.BodyHandlers.ofString())
                .orTimeout(5, TimeUnit.SECONDS).join();
        if (response.statusCode() != 200) throw new java.io.IOException("Ollama HTTP " + response.statusCode());
        var body = json.readTree(json.readTree(response.body()).path("response").asText());
        String category = body.path("category").asText();
        var score = body.path("confidence");
        if (!CATEGORIES.contains(category) || category.equals("Uncategorized") || !score.isNumber()
                || !score.asText().matches("0(?:\\.\\d+)?|1(?:\\.0+)?")) return Optional.empty();
        return Optional.of(new Prediction(category,score.decimalValue()));
    }
}
