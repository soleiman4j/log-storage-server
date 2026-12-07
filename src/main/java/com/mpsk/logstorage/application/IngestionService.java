package com.mpsk.logstorage.application;

import com.mpsk.logstorage.api.dto.IngestRequest;
import com.mpsk.logstorage.application.port.LogEntryWithHash;
import com.mpsk.logstorage.domain.IngestionResult;
import com.mpsk.logstorage.domain.LogEntry;
import com.mpsk.logstorage.domain.LogLevel;
import com.mpsk.logstorage.infrastructure.hash.Hashing;
import com.mpsk.logstorage.infrastructure.persistence.JdbcLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final JdbcLogRepository repository;

    public IngestionService(JdbcLogRepository repository) {
        this.repository = repository;
    }

    public IngestionResult ingest(IngestRequest request) {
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
}