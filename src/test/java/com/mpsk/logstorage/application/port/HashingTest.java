package com.mpsk.logstorage.application.port;

import com.mpsk.logstorage.infrastructure.hash.Hashing;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HashingTest {

    @Test
    void shouldProduceKnownSha256ForEmptyString() {
        assertThat(Hashing.sha256Hex(""))
                .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
    }

    @Test
    void shouldProduceKnownSha256ForHello() {
        assertThat(Hashing.sha256Hex("hello"))
                .isEqualTo("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824");
    }

    @Test
    void differentInputsShouldProduceDifferentHashes() {
        assertThat(Hashing.sha256Hex("a"))
                .isNotEqualTo(Hashing.sha256Hex("b"));
    }
}