package com.mpsk.logstorage.infrastructure.partition;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

@Component
public class PartitionManager {

    private static final Logger log = LoggerFactory.getLogger(PartitionManager.class);
    private static final DateTimeFormatter NAME_FMT = DateTimeFormatter.ofPattern("yyyy_MM_dd");

    private static final long ADVISORY_LOCK_KEY = 0x10A5_0001L;

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final int pastDays;
    private final int futureDays;

    public PartitionManager(JdbcTemplate jdbc,
                            Clock clock,
                            @Value("${logstorage.partition.past-days:7}") int pastDays,
                            @Value("${logstorage.partition.future-days:3}") int futureDays) {
        if (pastDays < 0 || futureDays < 0) {
            throw new IllegalArgumentException("past-days and future-days must be >= 0");
        }
        this.jdbc = jdbc;
        this.clock = clock;
        this.pastDays = pastDays;
        this.futureDays = futureDays;
    }

    @Scheduled(fixedDelayString = "PT15M", initialDelayString = "PT30S")
    @Transactional
    public void ensureUpcomingPartitions() {
        Boolean acquired = jdbc.queryForObject(
                "SELECT pg_try_advisory_xact_lock(?)", Boolean.class, ADVISORY_LOCK_KEY);

        if (Boolean.FALSE.equals(acquired)) {
            log.debug("Skipping partition check — another instance holds the lock");
            return;
        }

        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        for (int offset = -pastDays; offset <= futureDays; offset++) {
            createPartition(today.plusDays(offset));
        }
        log.info("Partition check complete: ensured {} days around {}",
                pastDays + futureDays + 1, today);
    }

    private void createPartition(LocalDate day) {
        String name = "logs_" + day.format(NAME_FMT);
        String from = day.atStartOfDay(ZoneOffset.UTC).toString();
        String to = day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toString();

        String sql = String.format(
                "CREATE TABLE IF NOT EXISTS %s PARTITION OF logs " +
                        "FOR VALUES FROM ('%s') TO ('%s')",
                name, from, to
        );

        jdbc.execute(sql);
        log.debug("Partition {} ensured", name);
    }
}