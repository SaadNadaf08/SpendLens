package dev.spendlens;

import org.junit.jupiter.api.Test;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FeedbackTest extends DatabaseTest {
    @Test
    void correctionAppliesToPastAndFuture() throws Exception {
        String token = register();
        String other = register();
        String header = "Date,Description,Debit,Credit\n";
        var upload = upload(token,header+"2025-01-01,Uber,1,\n2025-02-01,Uber,2,\n");
        String retry = "/api/uploads/"+upload.get("id").asText()+"/recategorize";
        mvc.perform(post(retry).header("Authorization",other)).andExpect(status().isNotFound());
        mvc.perform(post(retry).header("Authorization",token)).andExpect(status().isNoContent());
        var response = mvc.perform(get("/api/transactions").header("Authorization",token)).andReturn().getResponse();
        String id = json.readTree(response.getContentAsByteArray()).get(0).get("id").asText();
        String path = "/api/transactions/"+id+"/category";
        mvc.perform(patch(path).header("Authorization",other).contentType("application/json").content("{\"categoryId\":11}"))
                .andExpect(status().isNotFound());
        mvc.perform(patch(path).header("Authorization",token).contentType("application/json").content("{\"categoryId\":11}"))
                .andExpect(status().isNoContent());
        upload(token,header+"2025-03-01,UPI Uber,3,\n");
        mvc.perform(get("/api/transactions?categoryId=11").header("Authorization",token))
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].categorySource").value("USER"));
    }
}
