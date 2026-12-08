package com.mpsk.logstorage.application;

import com.mpsk.logstorage.AbstractIntegrationTest;
import com.mpsk.logstorage.api.dto.ApiLogLevel;
import com.mpsk.logstorage.api.dto.IngestRequest;
import com.mpsk.logstorage.domain.exception.PartitionNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IngestionServicePartitionIT extends AbstractIntegrationTest {

    @Autowired IngestionService service;
    @Autowired JdbcTemplate jdbc;

    private int countRows(String server) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM logs WHERE server_id = ?",
                Integer.class, server);
        return n == null ? 0 : n;
    }

    @Test
    void validBatch_shouldBePersistedAndCommitted() {
        String server = "s-" + UUID.randomUUID();
        var req = new IngestRequest(server, List.of(
                new IngestRequest.LogLine(
                        Instant.parse("2026-12-06T15:00:00Z"),
                        ApiLogLevel.INFO, "ok")));

        var result = service.ingest(req);

        assertThat(result.created()).isEqualTo(1);
        assertThat(countRows(server)).isEqualTo(1);
    }

    @Test
    void batchWithTimestampOutsideRange_shouldThrowAndRollbackEverything() {
        String server = "s-" + UUID.randomUUID();
        var req = new IngestRequest(server, List.of(
                new IngestRequest.LogLine(
                        Instant.parse("2026-12-06T15:00:00Z"),
                        ApiLogLevel.INFO, "valid-row"),
                new IngestRequest.LogLine(
                        Instant.parse("2026-12-20T10:00:00Z"),
                        ApiLogLevel.INFO, "outside-range-row")));

        assertThatThrownBy(() -> service.ingest(req))
                .isInstanceOf(PartitionNotFoundException.class);

        assertThat(countRows(server)).isZero();
    }

    @Test
    void allRowsValid_shouldCommitAll() {
        String server = "s-" + UUID.randomUUID();
        var req = new IngestRequest(server, List.of(
                new IngestRequest.LogLine(
                        Instant.parse("2026-12-06T10:00:00Z"),
                        ApiLogLevel.INFO, "a"),
                new IngestRequest.LogLine(
                        Instant.parse("2026-12-06T11:00:00Z"),
                        ApiLogLevel.INFO, "b"),
                new IngestRequest.LogLine(
                        Instant.parse("2026-12-07T10:00:00Z"),
                        ApiLogLevel.INFO, "c")));

        var result = service.ingest(req);

        assertThat(result.created()).isEqualTo(3);
        assertThat(countRows(server)).isEqualTo(3);
    }
}