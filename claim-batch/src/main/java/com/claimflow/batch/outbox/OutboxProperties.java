package com.claimflow.batch.outbox;

import java.time.Duration;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("outbox")
public record OutboxProperties(
        @NotNull Duration pollInterval,
        @Min(1) int batchSize,
        @NotNull Duration lease,
        @Min(1) int maxAttempts,
        @NotNull Duration baseDelay,
        @NotNull Duration maxDelay
) {

    /** 실패할 때마다 대기 시간을 두 배로 늘린다. 장애가 난 병원에 요청이 몰리지 않게 하기 위함이다. */
    public Duration delayAfter(int failures) {
        // 2의 거듭제곱이 너무 커져 넘치지 않도록 지수를 제한한다.
        Duration delay = baseDelay.multipliedBy(1L << Math.min(failures - 1, 20));
        return delay.compareTo(maxDelay) > 0 ? maxDelay : delay;
    }
}
