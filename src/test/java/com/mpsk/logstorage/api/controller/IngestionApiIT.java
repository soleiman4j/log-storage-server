package com.mpsk.logstorage.api.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mpsk.logstorage.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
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
}