package com.claimflow.batch.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class OutboxPropertiesTest {

    private final OutboxProperties properties = new OutboxProperties(Duration.ofSeconds(5), 20,
            Duration.ofSeconds(60), 8, Duration.ofSeconds(10), Duration.ofMinutes(10));

    @Test
    void 실패할수록_두_배씩_늘어나고_최대값을_넘지_않는다() {
        assertThat(properties.delayAfter(1)).isEqualTo(Duration.ofSeconds(10));
        assertThat(properties.delayAfter(2)).isEqualTo(Duration.ofSeconds(20));
        assertThat(properties.delayAfter(3)).isEqualTo(Duration.ofSeconds(40));
        assertThat(properties.delayAfter(7)).isEqualTo(Duration.ofMinutes(10));
        assertThat(properties.delayAfter(1000)).isEqualTo(Duration.ofMinutes(10));
    }
}
