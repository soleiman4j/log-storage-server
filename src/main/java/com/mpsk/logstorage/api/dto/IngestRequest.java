package com.mpsk.logstorage.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;

public record IngestRequest(
        @NotBlank String serverId,
        @NotEmpty @Valid List<LogLine> logs
) {
    public record LogLine(
            @NotNull Instant timestamp,
            @NotBlank String level,
            @NotBlank String message
    ) {}
}
