package com.mpsk.logstorage.application.port;

import com.mpsk.logstorage.domain.LogEntry;

public record LogEntryWithHash(LogEntry entry, String hash) {}