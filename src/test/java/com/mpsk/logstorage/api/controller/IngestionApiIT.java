package com.mpsk.logstorage.api.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mpsk.logstorage.AbstractIntegrationTest;
import com.mpsk.logstorage.infrastructure.config.TestClockConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class IngestionApiIT extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;

    @Test
    void blankServerId_shouldReturn400() throws Exception {
        mvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                json.writeValueAsString(Map.of(
                                        "serverId", " ",
                                        "logs", List.of(Map.of(
                                                "timestamp", "2026-12-06T10:15:20Z",
                                                "level", "INFO",
                                                "message", "x"
                                        ))
                                ))
                        )
                )
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownLevel_shouldReturn400() throws Exception {
        mvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                json.writeValueAsString(Map.of(
                                        "serverId", "payment-server",
                                        "logs", List.of(Map.of(
                                                "timestamp", "2026-12-06T10:15:20Z",
                                                "level", "CRITICAL",
                                                "message", "x"
                                        ))
                                ))
                        )
                )
                .andExpect(status().isBadRequest());
    }

    @Test
    void nullTimestamp_shouldReturn400() throws Exception {
        mvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                json.writeValueAsString(Map.of(
                                        "serverId", "payment-server",
                                        "logs", List.of(Map.of(
                                                "level", "INFO",
                                                "message", "x"
                                        ))
                                ))
                        ))
                .andExpect(status().isBadRequest());
    }

    @Test
    void emptyMessage_shouldReturn400() throws Exception {
        mvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                json.writeValueAsString(Map.of(
                                        "serverId", "payment-server",
                                        "logs", List.of(Map.of(
                                                "timestamp", "2026-12-06T10:15:20Z",
                                                "level", "INFO",
                                                "message", ""
                                        ))
                                ))
                        )
                )
                .andExpect(status().isBadRequest());
    }

    @Test
    void emptyLogsArray_shouldReturn400() throws Exception {
        mvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                json.writeValueAsString(Map.of(
                                        "serverId", "payment-server",
                                        "logs", List.of()
                                ))
                        )
                )
                .andExpect(status().isBadRequest());
    }

    @Test
    void validBatch_shouldReturn201WithCreatedCount() throws Exception {
        mvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                json.writeValueAsString(Map.of(
                                        "serverId", "payment-server",
                                        "logs", List.of(Map.of(
                                                "timestamp", "2026-12-06T10:15:20Z",
                                                "level", "INFO",
                                                "message", "Payment completed orderId=123"
                                        ))
                                ))
                        ))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created").value(1))
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void multipleLogsInBatch_shouldReturnCorrectCount() throws Exception {
        mvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                json.writeValueAsString(Map.of(
                                        "serverId", "order-server",
                                        "logs", List.of(
                                                Map.of("timestamp", "2026-12-06T11:00:00Z",
                                                        "level", "INFO", "message", "a"),
                                                Map.of("timestamp", "2026-12-06T11:00:01Z",
                                                        "level", "ERROR", "message", "b"),
                                                Map.of("timestamp", "2026-12-06T11:00:02Z",
                                                        "level", "WARN", "message", "c")
                                        )
                                ))
                        ))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created").value(3));
    }

    @Test
    void timestampYearOutsideRange_shouldReturn400() throws Exception {
        var payload = json.writeValueAsString(Map.of(
                "serverId", "s",
                "logs", List.of(Map.of(
                        "timestamp", "2099-01-01T00:00:00Z",
                        "level", "INFO",
                        "message", "x"
                ))
        ));

        mvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest());
    }

    @Test
    void timestampYearInsideRange_shouldBeCreated() throws Exception {
        var payload = json.writeValueAsString(Map.of(
                "serverId", "s",
                "logs", List.of(Map.of(
                        "timestamp", "2026-12-06T10:00:00Z",
                        "level", "INFO",
                        "message", "x"
                ))
        ));

        mvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated());
    }

    @Test
    void retryingSameBatch_shouldNotDuplicateInDatabase() throws Exception {
        String payload = json.writeValueAsString(Map.of(
                "serverId", "idem-server",
                "logs", List.of(Map.of(
                        "timestamp", "2026-12-06T12:00:00Z",
                        "level", "INFO",
                        "message", "idempotent-line"
                ))
        ));

        mvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created").value(1));

        mvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created").value(1));

        mvc.perform(MockMvcRequestBuilders
                        .get("/api/v1/logs")
                        .param("from", "2026-12-06T11:59:00Z")
                        .param("to", "2026-12-06T12:01:00Z")
                        .param("serverId", "idem-server"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }
}