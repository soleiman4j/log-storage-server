package com.mpsk.logstorage.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public record IngestRequest(

        @NotBlank
        @Size(max = 100)
        String serverId,

        @NotEmpty
        @Size(max = 1000)
        @Valid
        List<LogLine> logs

) {
    public record LogLine(

            @NotNull
            Instant timestamp,

            @NotNull
            ApiLogLevel level,

            @NotBlank
            @Size(max = 2000)
            String message

    ) {}
}
