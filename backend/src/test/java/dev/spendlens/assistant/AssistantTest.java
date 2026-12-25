package dev.spendlens.assistant;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.assertj.core.api.Assertions.assertThat;
import static dev.spendlens.assistant.AssistantController.*;

class AssistantTest {
    @ParameterizedTest
    @CsvSource({"income,INCOME","top category,CATEGORY","leading merchant,MERCHANT","highest day,PEAK_DAY",
            "compare spending,COMPARISON","recurring payments,RECURRING","weather,UNKNOWN"})
    void offline(String text, Topic topic) {
        var controller = new AssistantController(new QuestionClassifier(new ObjectMapper(),false,"",""));
        assertThat(controller.ask(new Question(text))).isEqualTo(new Answer(topic,"RULE"));
    }

    @Test
    void onlyKnownTopicsFromLocalModel() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/api/generate", exchange -> {
            var request = new String(exchange.getRequestBody().readAllBytes());
            String topic = request.contains("paycheck") ? "INCOME" : "INVALID";
            byte[] body = ("{\"response\":\"{\\\"topic\\\":\\\""+topic+"\\\"}\"}").getBytes();
            exchange.sendResponseHeaders(200,body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        var classifier = new QuestionClassifier(new ObjectMapper(),true,"http://127.0.0.1:"+server.getAddress().getPort(),"test");
        try {
            var controller = new AssistantController(classifier);
            assertThat(controller.ask(new Question("my paycheck"))).isEqualTo(new Answer(Topic.INCOME,"OLLAMA"));
            assertThat(controller.ask(new Question("What is the meaning of life?")).topic()).isEqualTo(Topic.UNKNOWN);
            assertThat(controller.ask(new Question("Should I invest my income?")).topic()).isEqualTo(Topic.UNKNOWN);
            assertThat(classifier.classify("bad")).isEqualTo(Topic.UNKNOWN);
        } finally { server.stop(0); }
        assertThat(classifier.classify("offline")).isEqualTo(Topic.UNKNOWN);
    }
}
