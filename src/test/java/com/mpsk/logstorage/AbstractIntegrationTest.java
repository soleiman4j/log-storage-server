package com.mpsk.logstorage;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.time.ZoneOffset;

@SpringBootTest
@Testcontainers
public abstract class AbstractIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = createPostgres();

    private static PostgreSQLContainer<?> createPostgres() {
        var pg = new PostgreSQLContainer<>("postgres:16-alpine");
        pg.withDatabaseName("logs");
        pg.withUsername("logs");
        pg.withPassword("logs");
        return pg;
    }

    @DynamicPropertySource
    static void registerDataSourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",      POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @BeforeEach
    void ensureTestPartitions() {
        createPartitionIfMissing(LocalDate.of(2026, 12, 6));
        createPartitionIfMissing(LocalDate.of(2026, 12, 7));
    }

    private void createPartitionIfMissing(LocalDate day) {
        String name = "logs_" + day.toString().replace('-', '_');
        String from = day.atStartOfDay(ZoneOffset.UTC).toString();
        String to = day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toString();
        jdbcTemplate.execute(
                "CREATE TABLE IF NOT EXISTS " + name + " PARTITION OF logs " + "FOR VALUES FROM ('" + from + "') TO ('" + to + "')"
        );
    }
}