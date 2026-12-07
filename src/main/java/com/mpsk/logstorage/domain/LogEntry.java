package com.mpsk.logstorage.domain;

import java.time.Instant;

public record LogEntry(
        String serverId,
        Instant timestamp,
        LogLevel level,
        String message
) {
}