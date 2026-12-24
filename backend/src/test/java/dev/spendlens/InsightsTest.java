package dev.spendlens;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class InsightsTest extends DatabaseTest {
    ResultActions insight(String token, String path) throws Exception {
        return mvc.perform(get("/api/insights/"+path).header("Authorization",token)).andExpect(status().isOk());
    }

    @Test
    void sixMonths() throws Exception {
        String token = register();
        upload(token,SyntheticStatementGenerator.sixMonths());
        insight(token,"monthly?from=2025-01&to=2025-06").andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[5].incomePaise").value(8000000));
        insight(token,"categories?month=2025-01").andExpect(jsonPath("$[0].category").value("Rent"))
                .andExpect(jsonPath("$[0].spendPaise").value(1500000));
        insight(token,"top-merchants?month=2025-01&limit=1").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].merchant").value("RENT"));
        insight(token,"recurring").andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].nextDueDate").value("2025-07-04"));
    }

    @Test
    void excludesTransfersAndInvestments() throws Exception {
        String token = register();
        upload(token,"Date,Remarks,Dr,Cr\n2025-01-01,Transfer,10,\n2025-01-02,SIP,20,\n2025-01-03,Uber,0.01,");
        String url = "monthly?from=2025-01&to=2025-01";
        insight(token,url).andExpect(jsonPath("$[0].spendPaise").value(1));
        insight(token,url+"&includeTransfers=true").andExpect(jsonPath("$[0].spendPaise").value(3001));
        insight(token,"categories?month=2025-01").andExpect(jsonPath("$[0].percentage").value(100));
    }
}
