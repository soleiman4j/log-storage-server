package com.mpsk.logstorage.api.dto;

import java.time.Instant;

public record LogResponse(
        long id,
        String serverId,
        Instant timestamp,
        String level,
        String message
) {}