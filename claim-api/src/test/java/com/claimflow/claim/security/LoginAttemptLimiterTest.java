package com.claimflow.claim.security;

import static com.claimflow.claim.security.LoginAttemptLimiter.Result.ALLOWED;
import static com.claimflow.claim.security.LoginAttemptLimiter.Result.BLOCKED;
import static com.claimflow.claim.security.LoginAttemptLimiter.Result.JUST_BLOCKED;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class LoginAttemptLimiterTest {

    private final AtomicLong nanos = new AtomicLong();
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(3, Duration.ofMinutes(10), nanos::get);

    @Test
    void 정한_횟수까지만_허용하고_시간이_지나면_풀린다() {
        assertThat(IntStream.range(0, 5).mapToObj(i -> attempt("a")).toList())
                .containsExactly(ALLOWED, ALLOWED, ALLOWED, JUST_BLOCKED, BLOCKED);

        nanos.addAndGet(Duration.ofMinutes(9).toNanos());
        assertThat(attempt("a")).isEqualTo(BLOCKED);

        // 막힌 동안 다시 시도해도 풀리는 시각은 늦춰지지 않는다
        nanos.addAndGet(Duration.ofMinutes(1).toNanos());
        assertThat(attempt("a")).isEqualTo(ALLOWED);
    }

    @Test
    void 다른_계정으로_성공해도_막힌_계정은_풀리지_않는다() {
        IntStream.range(0, 4).forEach(i -> attempt("admin1"));
        attempt("reviewer1");
        limiter.reset("ip", "reviewer1");

        assertThat(attempt("admin1")).isEqualTo(BLOCKED);
    }

    @Test
    void 동시에_보내도_정한_횟수만_통과한다() {
        long allowed = IntStream.range(0, 200).parallel().filter(i -> attempt("a") == ALLOWED).count();

        assertThat(allowed).isEqualTo(3);
    }

    @Test
    void 아이디가_없거나_아주_길어도_센다() {
        IntStream.range(0, 3).forEach(i -> attempt(null));
        IntStream.range(0, 3).forEach(i -> attempt("x".repeat(1000 + i)));

        assertThat(attempt(null)).isEqualTo(JUST_BLOCKED);
        assertThat(attempt("x".repeat(5000))).isEqualTo(JUST_BLOCKED);
    }

    private LoginAttemptLimiter.Result attempt(String username) {
        return limiter.tryAttempt("ip", username);
    }
}
