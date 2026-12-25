package dev.spendlens.assistant;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.spendlens.assistant.AssistantController.Topic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Component
class QuestionClassifier {
    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json;
    private final boolean enabled;
    private final String url;
    private final String model;

    QuestionClassifier(ObjectMapper json, @Value("${categorizer.llm.enabled}") boolean enabled,
                       @Value("${categorizer.llm.baseUrl}") String url,
                       @Value("${categorizer.llm.model}") String model) {
        this.json = json;
        this.enabled = enabled;
        this.url = url;
        this.model = model;
    }

    Topic classify(String question) {
        if (!enabled) return Topic.UNKNOWN;
        try {
            URI uri = URI.create(url + "/api/generate");
            if (!Set.of("localhost","127.0.0.1","[::1]","ollama").contains(uri.getHost())) return Topic.UNKNOWN;
            String prompt = "Classify this bank statement question. Return JSON with one topic from "
                    + Arrays.toString(Topic.values()) + ". Use UNKNOWN for advice or unrelated questions. Question: "
                    + question;
            var format = Map.of("type","object","required",List.of("topic"),"properties",
                    Map.of("topic",Map.of("type","string","enum",Topic.values())));
            var payload = Map.of("model",model,"stream",false,"prompt",prompt,"format",format,
                    "keep_alive","30m","options",Map.of("temperature",0,"num_ctx",512,"num_thread",2,"num_predict",24));
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(5))
                    .header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload))).build();
            var response = client.sendAsync(request,HttpResponse.BodyHandlers.ofString())
                    .orTimeout(5,TimeUnit.SECONDS).join();
            if (response.statusCode()!=200) return Topic.UNKNOWN;
            var result = json.readTree(response.body()).path("response").asText();
            return Topic.valueOf(json.readTree(result).path("topic").asText());
        } catch (Exception ignored) {
            return Topic.UNKNOWN;
        }
    }
}
