package com.mpsk.logstorage.api.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class IngestRequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    private IngestRequest validRequest() {
        return new IngestRequest(
                "payment-server",
                List.of(
                        new IngestRequest.LogLine(
                                Instant.parse("2026-12-06T10:15:20Z"),
                                ApiLogLevel.INFO,
                                "Payment completed orderId=123"
                        )
                )
        );
    }

    @Test
    void validRequest_shouldHaveNoViolations() {
        assertThat(validator.validate(validRequest())).isEmpty();
    }

    @Test
    void blankServerId_shouldViolate() {
        var req = new IngestRequest(" ", validRequest().logs());
        Set<ConstraintViolation<IngestRequest>> violations = validator.validate(req);
        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("serverId"));
    }

    @Test
    void serverIdTooLong_shouldViolate() {
        var req = new IngestRequest("x".repeat(101), validRequest().logs());
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("serverId"));
    }

    @Test
    void emptyLogs_shouldViolate() {
        var req = new IngestRequest("payment-server", List.of());
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("logs"));
    }

    @Test
    void tooManyLogs_shouldViolate() {
        var logs = new java.util.ArrayList<IngestRequest.LogLine>();
        for (int i = 0; i < 1001; i++) {
            logs.add(new IngestRequest.LogLine(
                    Instant.now(), ApiLogLevel.INFO, "msg"));
        }
        var req = new IngestRequest("payment-server", logs);
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("logs"));
    }

    @Test
    void nullTimestampInLine_shouldViolate() {
        var req = new IngestRequest("payment-server", List.of(
                new IngestRequest.LogLine(null, ApiLogLevel.INFO, "msg")));
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().contains("timestamp"));
    }

    @Test
    void nullLevelInLine_shouldViolate() {
        var req = new IngestRequest("payment-server", List.of(
                new IngestRequest.LogLine(Instant.now(), null, "msg")));
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().contains("level"));
    }

    @Test
    void blankMessageInLine_shouldViolate() {
        var req = new IngestRequest("payment-server", List.of(
                new IngestRequest.LogLine(Instant.now(), ApiLogLevel.INFO, " ")));
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().contains("message"));
    }

    @Test
    void messageTooLong_shouldViolate() {
        var req = new IngestRequest("payment-server", List.of(
                new IngestRequest.LogLine(Instant.now(), ApiLogLevel.INFO, "x".repeat(2001))));
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().contains("message"));
    }

    @Test
    void nullServerId_shouldViolate() {
        var req = new IngestRequest(null, validRequest().logs());

        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("serverId"));
    }

    @Test
    void nullLogs_shouldViolate() {
        var req = new IngestRequest("payment-server", null);

        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("logs"));
    }

    @Test
    void nullMessage_shouldViolate() {
        var req = new IngestRequest("payment-server", List.of(
                new IngestRequest.LogLine(
                        Instant.now(),
                        ApiLogLevel.INFO,
                        null
                )
        ));

        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().contains("message"));
    }

    @Test
    void maximumAllowedServerIdLength_shouldBeValid() {
        var req = new IngestRequest(
                "x".repeat(100),
                validRequest().logs()
        );

        assertThat(validator.validate(req)).isEmpty();
    }

    @Test
    void maximumAllowedMessageLength_shouldBeValid() {
        var req = new IngestRequest(
                "payment-server",
                List.of(new IngestRequest.LogLine(
                            Instant.now(),
                        ApiLogLevel.INFO,
                        "x".repeat(2000)
                ))
        );

        assertThat(validator.validate(req)).isEmpty();
    }

    @Test
    void maximumAllowedLogsCount_shouldBeValid() {
        var logs = Collections.nCopies(
                1000,
                new IngestRequest.LogLine(
                        Instant.now(),
                        ApiLogLevel.INFO,
                        "msg"
                )
        );

        var req = new IngestRequest("payment-server", logs);

        assertThat(validator.validate(req)).isEmpty();
    }
}