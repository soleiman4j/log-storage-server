package com.mpsk.logstorage.api.dto;

import com.mpsk.logstorage.domain.LogLevel;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

class ApiLogLevelTest {

    @Test
    void shouldEquals() {
        Set<String> logLevelDomainNames = Arrays.stream(LogLevel.values())
                .map(Enum::name)
                .collect(Collectors.toSet());

        for (ApiLogLevel apiLevel : ApiLogLevel.values()) {
            Assertions.assertThat(logLevelDomainNames)
                    .as("API level %s must exist in domain LogLevel", apiLevel)
                    .contains(apiLevel.name());
        }
    }
}