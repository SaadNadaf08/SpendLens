package dev.spendlens;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AnomalyTest extends DatabaseTest {
    @Test
    void injectedCasesAndDismissal() throws Exception {
        String token = register();
        String other = register();
        upload(token,SyntheticStatementGenerator.sixMonths());
        String path = "/api/anomalies";
        var response = mvc.perform(get(path).header("Authorization",token)).andExpect(status().isOk())
                .andReturn().getResponse();
        var flags = json.readTree(response.getContentAsByteArray());
        assertThat(flags.size()).isBetween(3,5);
        var cases = new java.util.ArrayList<String>();
        flags.forEach(f -> cases.add(f.get("merchant").asText()+" "+f.get("type").asText()));
        assertThat(cases).contains("SWIGGY POSSIBLE_DUPLICATE","UBER LARGE_FOR_CATEGORY","NEW OUTLET NEW_MERCHANT_LARGE");
        String dismiss = path+"/"+flags.get(0).get("id").asText()+"/dismiss";
        mvc.perform(get(path).header("Authorization",other)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post(dismiss).header("Authorization",other)).andExpect(status().isNotFound());
        mvc.perform(post(dismiss).header("Authorization",token)).andExpect(status().isNoContent());
        mvc.perform(get(path+"?dismissed=true").header("Authorization",token)).andExpect(jsonPath("$.length()").value(1));
    }
}
