package com.claimflow.claim.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

class AgentCallLimiterTest {

    private final AtomicLong nanos = new AtomicLong();
    private final AgentCallLimiter limiter = new AgentCallLimiter(2, nanos::get);

    @Test
    void 토큰마다_따로_세고_1분이_지나면_다시_허용한다() {
        assertThat(limiter.tryCall(1)).isTrue();
        assertThat(limiter.tryCall(1)).isTrue();
        assertThat(limiter.tryCall(1)).isFalse();
        assertThat(limiter.tryCall(2)).isTrue();

        nanos.addAndGet(Duration.ofSeconds(59).toNanos());
        assertThat(limiter.tryCall(1)).isFalse();
        nanos.addAndGet(Duration.ofSeconds(1).toNanos());
        assertThat(limiter.tryCall(1)).isTrue();
    }
}
