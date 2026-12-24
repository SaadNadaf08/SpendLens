package dev.spendlens;

import org.junit.jupiter.api.Test;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthTest extends DatabaseTest {
    private static final String BODY = """
            {"email":"auth@example.org","password":"testing"}
            """;

    @Test
    void registerThenLogin() throws Exception {
        mvc.perform(post("/api/auth/register").contentType("application/json").content(BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isString());
        mvc.perform(post("/api/auth/register").contentType("application/json").content(BODY))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").exists());
        mvc.perform(post("/api/auth/login").contentType("application/json").content(BODY.replace("testing", "wrong")))
                .andExpect(status().isUnauthorized());
        var result = mvc.perform(post("/api/auth/login").contentType("application/json").content(BODY))
                .andExpect(status().isOk()).andReturn();
        String token = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(result.getResponse().getContentAsString()).get("token").asText();
        mvc.perform(get("/api/health").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/api/health").header("Authorization", "Bearer " + token + "x"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void requiresToken() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
        mvc.perform(post("/api/auth/register").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
    }
}
