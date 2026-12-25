package dev.spendlens;

import org.junit.jupiter.api.Test;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DemoTest extends DatabaseTest {
    String demo() throws Exception {
        var response = mvc.perform(post("/api/auth/demo")).andExpect(status().isOk()).andReturn().getResponse();
        return "Bearer " + json.readTree(response.getContentAsByteArray()).get("token").asText();
    }

    @Test
    void oneSeedReadOnlyAndIsolated() throws Exception {
        String token = demo();
        mvc.perform(get("/api/uploads").header("Authorization",demo()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].acceptedCount").value(390));
        mvc.perform(get("/api/transactions?size=500").header("Authorization",token))
                .andExpect(jsonPath("$.length()").value(390));
        mvc.perform(get("/api/transactions").header("Authorization",register()))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/insights/recurring").header("Authorization",token))
                .andExpect(jsonPath("$.length()").value(3));
        for (String path : new String[]{"/api/uploads","/api/uploads/id/recategorize","/api/anomalies/id/dismiss"})
            mvc.perform(post(path).header("Authorization",token)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/transactions/id/category").header("Authorization",token))
                .andExpect(status().isForbidden());
    }

    @Test
    void assistantNeedsAuthenticationAndHasOfflineAnswers() throws Exception {
        String path = "/api/assistant";
        mvc.perform(post(path)).andExpect(status().isUnauthorized());
        mvc.perform(post(path).header("Authorization",demo()).contentType("application/json")
                .content("{\"question\":\"How much did I spend?\"}"))
                .andExpect(jsonPath("$.topic").value("SPENDING")).andExpect(jsonPath("$.source").value("RULE"));
        mvc.perform(post(path).header("Authorization",register()).contentType("application/json")
                .content("{\"question\":\" \"}")).andExpect(status().isBadRequest());
    }
}
