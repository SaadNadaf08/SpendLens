package dev.spendlens;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UploadTest extends DatabaseTest {
    @Test
    void idempotentAndPrivate() throws Exception {
        String token = register();
        String file = SyntheticStatementGenerator.sixMonths();
        var first = upload(token, file);
        assertThat(first.path("acceptedCount").asInt()).isEqualTo(390);
        assertThat(first.path("rejectedRows").size()).isEqualTo(3);
        var second = upload(token, file);
        assertThat(second.get("acceptedCount").asInt()).isZero();
        assertThat(second.get("duplicateCount").asInt()).isEqualTo(390);
        mvc.perform(get("/api/uploads").header("Authorization",token))
                .andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/uploads/" + first.get("id").asText()).header("Authorization",register()))
                .andExpect(status().isNotFound());
    }

    @Test
    void simultaneousFiles() throws Exception {
        String token = register();
        String csv = SyntheticStatementGenerator.bulk(300);
        var barrier = new CyclicBarrier(2);
        Callable<Integer> task = () -> {
            barrier.await(10,TimeUnit.SECONDS);
            return upload(token,csv).get("acceptedCount").asInt();
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(task);
            var b = pool.submit(task);
            assertThat(java.util.List.of(a.get(),b.get())).containsExactlyInAnyOrder(0,300);
        }
    }

    @Test
    void limits() throws Exception {
        String token = register();
        invalid(token,"text/csv","bad".getBytes(),422);
        invalid(token,"text/csv",new byte[5242881],413);
        invalid(token,"text/csv",SyntheticStatementGenerator.bulk(20001).getBytes(),413);
        invalid(token,"text/plain",new byte[0],415);
    }

    void invalid(String token, String type, byte[] bytes, int code) throws Exception {
        mvc.perform(multipart("/api/uploads").file(new MockMultipartFile("file","x.csv",type,bytes))
                        .header("Authorization",token))
                .andExpect(status().is(code)).andExpect(jsonPath("$.message").exists());
    }

    @Test
    void performance() throws Exception {
        String token = register();
        String csv = SyntheticStatementGenerator.bulk(20000);
        long start = System.nanoTime();
        var result = upload(token,csv);
        long elapsed = System.nanoTime()-start;
        System.out.println(elapsed/1000000 + " ms for 20,000 rows");
        assertThat(result.get("acceptedCount").asInt()).isEqualTo(20000);
        assertThat(elapsed).isLessThan(5000000000L);
    }
}
