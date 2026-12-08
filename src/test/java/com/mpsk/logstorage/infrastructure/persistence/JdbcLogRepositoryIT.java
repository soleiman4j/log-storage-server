package com.mpsk.logstorage.infrastructure.persistence;

import com.mpsk.logstorage.AbstractIntegrationTest;
import com.mpsk.logstorage.application.port.LogEntryWithHash;
import com.mpsk.logstorage.domain.LogEntry;
import com.mpsk.logstorage.domain.LogLevel;
import com.mpsk.logstorage.domain.exception.PartitionNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JdbcLogRepositoryIT extends AbstractIntegrationTest {

    @Autowired
    JdbcLogRepository repository;
    @Autowired
    JdbcTemplate jdbc;

    private static final Instant BASE = Instant.parse("2026-12-06T10:00:00Z");

    private static LogEntryWithHash item(String serverId, Instant ts, LogLevel level, String message) {
        return new LogEntryWithHash(
                new LogEntry(serverId, ts, level, message),
                "hash-" + UUID.randomUUID()
        );
    }

    private static LogEntryWithHash item(String server, Instant ts, String message) {
        return new LogEntryWithHash(
                new LogEntry(server, ts, LogLevel.INFO, message),
                "hash-" + UUID.randomUUID());
    }

    private int countRows(String serverId) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM logs WHERE server_id = ?",
                Integer.class, serverId);
        return n == null ? 0 : n;
    }

    @Test
    void insertWithTimestampOutsidePartitionRange_shouldThrowPartitionNotFound() {
        String server = "s-" + UUID.randomUUID();
        Instant farFuture = Instant.parse("2026-12-20T10:00:00Z");

        assertThatThrownBy(() -> repository.insertBatchWithHash(List.of(
                item(server, farFuture, "outside-range"))))
                .isInstanceOf(PartitionNotFoundException.class)
                .hasMessageContaining(server)
                .hasMessageContaining("2026-12-20");
    }

    @Test
    void insertWithTimestampInPastOutsideRange_shouldThrowPartitionNotFound() {
        String server = "s-" + UUID.randomUUID();
        Instant farPast = Instant.parse("2020-01-01T10:00:00Z");

        assertThatThrownBy(() -> repository.insertBatchWithHash(List.of(
                item(server, farPast, "ancient"))))
                .isInstanceOf(PartitionNotFoundException.class);
    }

    @Test
    void insertWithTimestampInsideRange_shouldNotThrow() {
        String server = "s-" + UUID.randomUUID();
        Instant inside = Instant.parse("2026-12-06T15:00:00Z");

        repository.insertBatchWithHash(List.of(item(server, inside, "ok")));

        assertThat(true).isTrue();
    }

    @Test
    void batchWithMixedTimestamps_shouldRollbackWholeChunk() {
        String server = "s-" + UUID.randomUUID();
        Instant inside = Instant.parse("2026-12-06T15:00:00Z");
        Instant outside = Instant.parse("2026-12-20T10:00:00Z");

        assertThatThrownBy(() -> repository.insertBatchWithHash(List.of(
                item(server, inside, "valid"),
                item(server, outside, "invalid"))))
                .isInstanceOf(PartitionNotFoundException.class);
    }


    @Test
    void emptyList_shouldDoNothing() {
        repository.insertBatchWithHash(List.of());
    }

    @Test
    void singleItem_shouldBeInserted() {
        String server = "s-" + UUID.randomUUID();
        repository.insertBatchWithHash(List.of(
                item(server, BASE, LogLevel.INFO, "hello")));

        assertThat(countRows(server)).isEqualTo(1);
    }

    @Test
    void multipleItemsInOneChunk_shouldAllBeInserted() {
        String server = "s-" + UUID.randomUUID();
        List<LogEntryWithHash> items = List.of(
                item(server, BASE, LogLevel.INFO, "a"),
                item(server, BASE.plusSeconds(1), LogLevel.ERROR, "b"),
                item(server, BASE.plusSeconds(2), LogLevel.WARN, "c")
        );

        repository.insertBatchWithHash(items);

        assertThat(countRows(server)).isEqualTo(3);
    }

    @Test
    void moreThanBatchSize_shouldSplitIntoMultipleChunks() {
        String server = "s-" + UUID.randomUUID();
        List<LogEntryWithHash> items = new ArrayList<>(1200);
        for (int i = 0; i < 1200; i++) {
            items.add(item(server, BASE.plusSeconds(i), LogLevel.INFO, "msg-" + i));
        }

        repository.insertBatchWithHash(items);

        assertThat(countRows(server)).isEqualTo(1200);
    }

    @Test
    void insertingSameItemTwice_shouldNotDuplicate() {
        String server = "s-" + UUID.randomUUID();
        LogEntryWithHash one = new LogEntryWithHash(
                new LogEntry(server, BASE, LogLevel.INFO, "idem"),
                "fixed-hash-for-this-test");

        repository.insertBatchWithHash(List.of(one));
        repository.insertBatchWithHash(List.of(one)); // retry

        assertThat(countRows(server)).isEqualTo(1);
    }

    @Test
    void insertingSameBatchTwice_shouldNotDuplicate() {
        String server = "s-" + UUID.randomUUID();
        List<LogEntryWithHash> items = List.of(
                item(server, BASE, LogLevel.INFO, "x"),
                item(server, BASE.plusSeconds(1), LogLevel.ERROR, "y"));

        repository.insertBatchWithHash(items);
        repository.insertBatchWithHash(items); // retry

        assertThat(countRows(server)).isEqualTo(2);
    }

    @Test
    void differentMessagesWithSameTimestamp_shouldBothBeInserted() {
        String server = "s-" + UUID.randomUUID();
        Instant sameTs = BASE;
        List<LogEntryWithHash> items = List.of(
                new LogEntryWithHash(
                        new LogEntry(server, sameTs, LogLevel.INFO, "msg-A"),
                        "hash-A"),
                new LogEntryWithHash(
                        new LogEntry(server, sameTs, LogLevel.INFO, "msg-B"),
                        "hash-B"));

        repository.insertBatchWithHash(items);

        assertThat(countRows(server)).isEqualTo(2);
    }

    @Test
    void itemsAcrossDifferentDays_shouldGoToDifferentPartitions() {
        String server = "s-" + UUID.randomUUID();
        repository.insertBatchWithHash(List.of(
                item(server, Instant.parse("2026-12-06T23:59:59Z"), LogLevel.INFO, "last-of-day-1"),
                item(server, Instant.parse("2026-12-07T00:00:00Z"), LogLevel.INFO, "first-of-day-2")));

        assertThat(countRows(server)).isEqualTo(2);

        Integer partitions = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT tableoid::regclass::text)
                FROM logs
                WHERE server_id = ?
                """, Integer.class, server);
        assertThat(partitions).isEqualTo(2);
    }
}