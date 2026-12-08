package com.mpsk.logstorage.api.controller;

import com.mpsk.logstorage.api.dto.IngestRequest;
import com.mpsk.logstorage.application.IngestionService;
import com.mpsk.logstorage.domain.IngestionResult;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/logs")
public class IngestionController {

    private final IngestionService ingestionService;

    public IngestionController(IngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @PostMapping
    public ResponseEntity<IngestionResult> ingest(@Valid @RequestBody IngestRequest request) {
        IngestionResult result = ingestionService.ingest(request);
        return ResponseEntity
                .created(URI.create("/api/v1/logs?serverId=" + request.serverId()))
                .body(result);
    }
}