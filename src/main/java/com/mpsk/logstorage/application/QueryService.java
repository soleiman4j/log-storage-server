package com.mpsk.logstorage.application;

import com.mpsk.logstorage.api.dto.LogResponse;
import com.mpsk.logstorage.domain.TimeRange;
import com.mpsk.logstorage.infrastructure.persistence.JdbcLogRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class QueryService {

    private static final int MAX_RANGE_DAYS = 7;
    private static final int MAX_LIMIT = 5000;

    private final JdbcLogRepository repository;

    public QueryService(JdbcLogRepository repository) {
        this.repository = repository;
    }

    public List<LogResponse> query(String serverId, String level, String keyword,
                                   Instant from, Instant to, int limit) {
        TimeRange timeRange = new TimeRange(from, to);
        if (ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
            throw new IllegalArgumentException(
                    "Range must be <= " + MAX_RANGE_DAYS + " days");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException(
                    "limit must be between 1 and " + MAX_LIMIT);
        }

        return repository.query(timeRange, serverId, level, keyword, limit);
    }
}