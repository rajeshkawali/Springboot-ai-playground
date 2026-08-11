package com.rajeshkawali.ai.memory;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemoryStrategyTest {

    @Test
    void fromValue_matchesCaseInsensitively() {
        assertThat(MemoryStrategy.fromValue("redis")).isEqualTo(MemoryStrategy.REDIS);
        assertThat(MemoryStrategy.fromValue("REDIS")).isEqualTo(MemoryStrategy.REDIS);
        assertThat(MemoryStrategy.fromValue("in-memory")).isEqualTo(MemoryStrategy.IN_MEMORY);
    }

    @Test
    void fromValue_unknownStrategyThrows() {
        assertThatThrownBy(() -> MemoryStrategy.fromValue("nope"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nope");
    }
}
