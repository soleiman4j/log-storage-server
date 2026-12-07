package com.mpsk.logstorage.infrastructure.partition;

import com.mpsk.logstorage.AbstractIntegrationTest;
import com.mpsk.logstorage.infrastructure.config.TestClockConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestClockConfig.class)
class PartitionManagerIT extends AbstractIntegrationTest {

    @Autowired PartitionManager manager;
    @Autowired JdbcTemplate jdbc;

    @Test
    void ensureUpcomingPartitions_shouldCreateRangeAroundToday() {
        manager.ensureUpcomingPartitions();

        assertThat(partitionExists("logs_2026_11_29")).isTrue(); // -7
        assertThat(partitionExists("logs_2026_12_06")).isTrue(); // today
        assertThat(partitionExists("logs_2026_12_09")).isTrue(); // +3
    }


    @Test
    void ensureUpcomingPartitions_shouldBeIdempotent() {
        manager.ensureUpcomingPartitions();
        manager.ensureUpcomingPartitions();

        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pg_inherits WHERE inhparent = 'logs'::regclass",
                Integer.class);
        assertThat(count).isNotNull().isGreaterThanOrEqualTo(11);
    }


    @Test
    void ensureUpcomingPartitions_shouldNotCreatePartitionOutsideRange() {
        manager.ensureUpcomingPartitions();

        assertThat(partitionExists("logs_2026_11_28")).isFalse();
        assertThat(partitionExists("logs_2026_12_10")).isFalse();
    }

    private boolean partitionExists(String name) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM pg_class WHERE relname = ?)",
                Boolean.class, name);
        return Boolean.TRUE.equals(exists);
    }
}