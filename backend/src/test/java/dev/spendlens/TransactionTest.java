package dev.spendlens;

import org.junit.jupiter.api.Test;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TransactionTest extends DatabaseTest {
    @Test
    void scopedFilters() throws Exception {
        String token = register();
        upload(token,SyntheticStatementGenerator.sixMonths());
        mvc.perform(get("/api/categories").header("Authorization",token)).andExpect(jsonPath("$.length()").value(17));
        String url = "/api/transactions?month=2025-06&categoryId=3&q=uber&page=1&size=10";
        mvc.perform(get(url).header("Authorization",token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(10)).andExpect(jsonPath("$[0].categorySource").value("RULE"));
        mvc.perform(get(url).header("Authorization",register())).andExpect(jsonPath("$.length()").value(0));
    }
}
