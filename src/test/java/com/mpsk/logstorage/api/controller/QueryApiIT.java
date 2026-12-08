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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class QueryApiIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private static final String FROM = "2026-12-06T00:00:00Z";
    private static final String TO   = "2026-12-07T00:00:00Z";

    private String uniqueServer() {
        return "query-s-" + UUID.randomUUID();
    }

    private void ingest(String serverId, String ts, String level, String message) throws Exception {
        mvc.perform(post("/api/v1/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "serverId", serverId,
                                "logs", List.of(Map.of(
                                        "timestamp", ts,
                                        "level", level,
                                        "message", message
                                ))
                        ))))
                .andExpect(status().isCreated());
    }

    @Test
    void queryByTimeRange_shouldReturnAllLogs() throws Exception {
        String server = uniqueServer();
        ingest(server, "2026-12-06T10:00:00Z", "INFO", "a");
        ingest(server, "2026-12-06T11:00:00Z", "ERROR", "b");

        mvc.perform(get("/api/v1/logs")
                        .param("from", FROM)
                        .param("to", TO)
                        .param("serverId", server))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void queryByServerId_shouldFilter() throws Exception {
        String s1 = uniqueServer();
        String s2 = uniqueServer();
        ingest(s1, "2026-12-06T10:00:00Z", "INFO", "from-s1");
        ingest(s2, "2026-12-06T10:00:00Z", "INFO", "from-s2");

        mvc.perform(get("/api/v1/logs")
                        .param("from", FROM)
                        .param("to", TO)
                        .param("serverId", s1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].serverId").value(s1))
                .andExpect(jsonPath("$[0].message").value("from-s1"));
    }

    @Test
    void queryByLevel_shouldFilter() throws Exception {
        String server = uniqueServer();
        ingest(server, "2026-12-06T10:00:00Z", "INFO", "info-msg");
        ingest(server, "2026-12-06T11:00:00Z", "ERROR", "error-msg");

        mvc.perform(get("/api/v1/logs")
                        .param("from", FROM)
                        .param("to", TO)
                        .param("serverId", server)
                        .param("level", "ERROR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].level").value("ERROR"))
                .andExpect(jsonPath("$[0].message").value("error-msg"));
    }

    @Test
    void queryByKeyword_shouldFilterByMessage() throws Exception {
        String server = uniqueServer();
        ingest(server, "2026-12-06T10:00:00Z", "INFO", "Payment completed orderId=123");
        ingest(server, "2026-12-06T11:00:00Z", "ERROR", "Payment failed orderId=124");

        mvc.perform(get("/api/v1/logs")
                        .param("from", FROM)
                        .param("to", TO)
                        .param("serverId", server)
                        .param("q", "failed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].message").value("Payment failed orderId=124"));
    }

    @Test
    void queryWithCombinedFilters_shouldApplyAll() throws Exception {
        String server = uniqueServer();
        ingest(server, "2026-12-06T10:00:00Z", "ERROR", "Payment failed");
        ingest(server, "2026-12-06T11:00:00Z", "INFO",  "Payment failed");
        ingest(server, "2026-12-06T12:00:00Z", "ERROR", "User logged in");

        mvc.perform(get("/api/v1/logs")
                        .param("from", FROM)
                        .param("to", TO)
                        .param("serverId", server)
                        .param("level", "ERROR")
                        .param("q", "Payment"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void queryWithLimit_shouldRespectLimit() throws Exception {
        String server = uniqueServer();
        for (int i = 0; i < 5; i++) {
            ingest(server, "2026-12-06T1" + i + ":00:00Z", "INFO", "m" + i);
        }

        mvc.perform(get("/api/v1/logs")
                        .param("from", FROM)
                        .param("to", TO)
                        .param("serverId", server)
                        .param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void queryShouldReturnNewestFirst() throws Exception {
        String server = uniqueServer();
        ingest(server, "2026-12-06T10:00:00Z", "INFO", "oldest");
        ingest(server, "2026-12-06T12:00:00Z", "INFO", "newest");

        mvc.perform(get("/api/v1/logs")
                        .param("from", FROM)
                        .param("to", TO)
                        .param("serverId", server))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].message").value("newest"))
                .andExpect(jsonPath("$[1].message").value("oldest"));
    }

    @Test
    void missingFrom_shouldReturn400() throws Exception {
        mvc.perform(get("/api/v1/logs").param("to", TO))
                .andExpect(status().isBadRequest());
    }

    @Test
    void missingTo_shouldReturn400() throws Exception {
        mvc.perform(get("/api/v1/logs").param("from", FROM))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rangeLargerThan7Days_shouldReturn400() throws Exception {
        mvc.perform(get("/api/v1/logs")
                        .param("from", "2026-12-01T00:00:00Z")
                        .param("to", "2026-12-10T00:00:00Z"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidLimit_shouldReturn400() throws Exception {
        mvc.perform(get("/api/v1/logs")
                        .param("from", FROM)
                        .param("to", TO)
                        .param("limit", "0"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void limitExceedingMax_shouldReturn400() throws Exception {
        mvc.perform(get("/api/v1/logs")
                        .param("from", FROM)
                        .param("to", TO)
                        .param("limit", "6000"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void missingFrom_shouldReturn400WithClearMessage() throws Exception {
        mvc.perform(get("/api/v1/logs").param("to", TO))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("missing_parameter"))
                .andExpect(jsonPath("$.parameter").value("from"));
    }

    @Test
    void missingTo_shouldReturn400WithClearMessage() throws Exception {
        mvc.perform(get("/api/v1/logs").param("from", FROM))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("missing_parameter"))
                .andExpect(jsonPath("$.parameter").value("to"));
    }

    @Test
    void fromAfterTo_shouldReturn400WithFromToMessage() throws Exception {
        mvc.perform(get("/api/v1/logs")
                        .param("from", "2026-12-07T00:00:00Z")
                        .param("to", "2026-12-06T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("from must be <= to"));
    }

    @Test
    void rangeLargerThan7Days_shouldReturn400WithRangeMessage() throws Exception {
        mvc.perform(get("/api/v1/logs")
                        .param("from", "2026-12-01T00:00:00Z")
                        .param("to", "2026-12-10T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Range must be <= 7 days"));
    }

    @Test
    void queryWithSameTimestamp_shouldReturnDeterministicOrderByIdDesc() throws Exception {
        String server = uniqueServer();
        ingest(server, "2026-12-06T10:00:00Z", "INFO", "first");
        ingest(server, "2026-12-06T10:00:00Z", "INFO", "second");
        ingest(server, "2026-12-06T10:00:00Z", "INFO", "third");

        mvc.perform(get("/api/v1/logs")
                        .param("from", FROM)
                        .param("to", TO)
                        .param("serverId", server))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].message").value("third"))
                .andExpect(jsonPath("$[1].message").value("second"))
                .andExpect(jsonPath("$[2].message").value("first"));
    }
}