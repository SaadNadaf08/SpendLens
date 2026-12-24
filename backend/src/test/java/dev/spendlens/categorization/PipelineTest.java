package dev.spendlens.categorization;

import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import java.net.InetSocketAddress;
import com.sun.net.httpserver.HttpServer;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PipelineTest {
    private final CategoryCache cache = mock(CategoryCache.class);
    private final LlmCategorizer llm = spy(new FakeLlmCategorizer());
    private final CategorizationPipeline pipeline = new CategorizationPipeline(cache,llm,true);

    @Test
    void precedenceAndCache() {
        var session = pipeline.new Upload();
        session.classify("UBER","Rent");
        session.classify("SWIGGY",null);
        verifyNoInteractions(llm,cache);
        when(cache.find("XYZ")).thenReturn(Optional.empty(),Optional.of("Shopping"));
        assertThat(session.classify("XYZ",null).source()).isEqualTo("LLM");
        session.classify("XYZ",null);
        assertThat(pipeline.new Upload().classify("XYZ",null).category()).isEqualTo("Shopping");
        verify(llm).predict("XYZ");
        verify(cache).save(eq("XYZ"),any());
    }

    @Test
    void limitAndFailure() {
        var session = pipeline.new Upload();
        doThrow(new IllegalStateException()).when(llm).predict("FAIL");
        assertThat(session.classify("FAIL",null).category()).isEqualTo("Uncategorized");
        for (int i=0;i<49;i++) session.classify("X"+i,null);
        assertThat(session.classify("LAST",null).source()).isEqualTo("NONE");
        verify(llm,times(50)).predict(any());
        assertThat(pipeline.new Upload().classify("LAST",null).source()).isEqualTo("LLM");
    }

    @Test
    void preloadIsOptInAndUsesAnEmptyMerchant() throws Exception {
        var event = mock(ApplicationReadyEvent.class);
        var context = mock(ConfigurableApplicationContext.class);
        var environment = new MockEnvironment();
        when(event.getApplicationContext()).thenReturn(context);
        when(context.getEnvironment()).thenReturn(environment);
        var requests = new LinkedBlockingQueue<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/api/generate", exchange -> {
            requests.add(new String(exchange.getRequestBody().readAllBytes()));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            var client = new OllamaLlmCategorizer("http://127.0.0.1:"+server.getAddress().getPort(),"model");
            client.preload(event);
            assertThat(requests.poll(250,TimeUnit.MILLISECONDS)).isNull();
            environment.setProperty("categorizer.llm.enabled", "true");
            client.preload(event);
            assertThat(requests.poll(5,TimeUnit.SECONDS)).doesNotContain("prompt");
            assertThat(requests.poll(5,TimeUnit.SECONDS)).contains("model","num_ctx","Merchant: \\n","\"num_predict\":1");
            new OllamaLlmCategorizer("invalid url","model").preload(event);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void validatesOllama() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/api/generate", exchange -> {
            String input = new String(exchange.getRequestBody().readAllBytes());
            String category = input.contains("TESTMERCHANT") ? "Shopping" : "Invalid";
            byte[] body = ("{\"response\":\"{\\\"category\\\":\\\"" + category + "\\\",\\\"confidence\\\":0.8}\"}").getBytes();
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        var client = new OllamaLlmCategorizer("http://127.0.0.1:"+server.getAddress().getPort(),"model");
        server.start();
        try {
            assertThat(client.predict("TESTMERCHANT").orElseThrow().category()).isEqualTo("Shopping");
            assertThat(client.predict("UNKNOWN")).isEmpty();
        } finally {
            server.stop(0);
        }
        assertThat(client.predict("OFFLINE")).isEmpty();
        assertThatThrownBy(() -> client.predictChecked("OFFLINE")).isInstanceOf(Exception.class);
    }
}
