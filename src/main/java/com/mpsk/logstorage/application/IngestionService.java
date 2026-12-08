package com.mpsk.logstorage.application;

import com.mpsk.logstorage.api.dto.IngestRequest;
import com.mpsk.logstorage.application.port.LogEntryWithHash;
import com.mpsk.logstorage.domain.IngestionResult;
import com.mpsk.logstorage.domain.LogEntry;
import com.mpsk.logstorage.domain.LogLevel;
import com.mpsk.logstorage.domain.exception.PartitionNotFoundException;
import com.mpsk.logstorage.infrastructure.hash.Hashing;
import com.mpsk.logstorage.infrastructure.persistence.JdbcLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final JdbcLogRepository repository;
    private final Clock clock;
    private final int pastDays;
    private final int futureDays;
    private final int minOffsetYears;
    private final int maxOffsetYears;

    public IngestionService(
            JdbcLogRepository repository,
            Clock clock,
            @Value("${logstorage.partition.past-days:7}") int pastDays,
            @Value("${logstorage.partition.future-days:3}") int futureDays,
            @Value("${logstorage.ingest.timestamp.min-offset-years:-5}") int minOffsetYears,
            @Value("${logstorage.ingest.timestamp.max-offset-years:1}") int maxOffsetYears) {
        if (minOffsetYears > maxOffsetYears) {
            throw new IllegalArgumentException(
                    "min-offset-years must be <= max-offset-years");
        }
        this.repository = repository;
        this.clock = clock;
        this.pastDays = pastDays;
        this.futureDays = futureDays;
        this.minOffsetYears = minOffsetYears;
        this.maxOffsetYears = maxOffsetYears;
    }

    public IngestionResult ingest(IngestRequest request) {
        validateRequest(request);
        List<LogEntryWithHash> enriched = new ArrayList<>(request.logs().size());

        for (IngestRequest.LogLine line : request.logs()) {
            LogEntry entry = new LogEntry(
                    request.serverId(),
                    line.timestamp(),
                    LogLevel.valueOf(line.level().name()),
                    line.message()
            );
            enriched.add(new LogEntryWithHash(entry, Hashing.sha256Hex(line.message())));
        }

        repository.insertBatchWithHash(enriched);

        log.debug("Ingested {} logs from {}", enriched.size(), request.serverId());
        return new IngestionResult(enriched.size());
    }

    private void validateRequest(IngestRequest request) {
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        Instant minAllowed = today.minusDays(pastDays).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant maxAllowed = today.plusDays(futureDays + 1).atStartOfDay(ZoneOffset.UTC).toInstant();

        int currentYear = today.getYear();
        int minYear = currentYear + minOffsetYears;
        int maxYear = currentYear + maxOffsetYears;

        for (IngestRequest.LogLine line : request.logs()) {
            int year = line.timestamp().atZone(ZoneOffset.UTC).getYear();
            if (year < minYear || year > maxYear) {
                throw new IllegalArgumentException(
                        "timestamp year out of sane range [" + minYear + ", " + maxYear + "]: "
                                + line.timestamp());
            }

            if (line.timestamp().isBefore(minAllowed) || !line.timestamp().isBefore(maxAllowed)) {
                throw new PartitionNotFoundException(
                        request.serverId(), line.timestamp(), null);
            }
        }
    }
}