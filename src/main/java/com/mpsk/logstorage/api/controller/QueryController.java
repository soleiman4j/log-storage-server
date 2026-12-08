package com.mpsk.logstorage.api.controller;

import com.mpsk.logstorage.api.dto.LogResponse;
import com.mpsk.logstorage.application.QueryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/logs")
public class QueryController {

    private final QueryService queryService;

    public QueryController(QueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    public List<LogResponse> query(
            @RequestParam(required = false) String serverId,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String q,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "1000") int limit) {

        return queryService.query(serverId, level, q, from, to, limit);
    }
}