package com.mpsk.logstorage.api.controller;

import com.mpsk.logstorage.api.ApiExceptionHandler;
import com.mpsk.logstorage.application.IngestionService;
import com.mpsk.logstorage.domain.exception.PartitionNotFoundException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {IngestionController.class, ApiExceptionHandler.class})
class PartitionNotFoundHandlerTest {

    @Autowired MockMvc mvc;

    @MockitoBean
    IngestionService ingestionService;

    @Test
    void partitionNotFound_shouldReturn500WithDetails() throws Exception {
        given(ingestionService.ingest(ArgumentMatchers.any()))
                .willThrow(new PartitionNotFoundException(
                        "payment-server",
                        Instant.parse("2026-12-20T10:00:00Z"),
                        null));

        mvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "serverId": "payment-server",
                                  "logs": [{
                                    "timestamp": "2026-12-20T10:00:00Z",
                                    "level": "INFO",
                                    "message": "x"
                                  }]
                                }
                                """))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("partition_not_found"))
                .andExpect(jsonPath("$.serverId").value("payment-server"))
                .andExpect(jsonPath("$.timestamp").value("2026-12-20T10:00:00Z"));
    }
}