package dev.spendlens;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class DatabaseTest {
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"));
        properties.add("JWT_SECRET", java.util.UUID.randomUUID()::toString);
        postgres.start();
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;

}

class MigrationTest extends DatabaseTest {
    @Test
    void migratesEmptyDatabase() {
        assertThat(db.queryForObject("select count(*) from flyway_schema_history where success and version='1'", Integer.class)).isOne();
        assertThat(db.queryForObject("select count(*) from information_schema.tables where table_name='transactions' and table_schema='public'", Integer.class)).isOne();
    }
}


