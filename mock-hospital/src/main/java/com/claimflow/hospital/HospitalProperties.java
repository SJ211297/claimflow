package com.claimflow.hospital;

import java.time.Duration;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param failureRate 처리하지 않고 503을 돌려줄 확률
 * @param delayRate   처리는 끝냈지만 응답을 늦게 보낼 확률
 * @param delay       늦출 시간
 */
@Validated
@ConfigurationProperties("hospital")
public record HospitalProperties(
        @DecimalMin("0") @DecimalMax("1") double failureRate,
        @DecimalMin("0") @DecimalMax("1") double delayRate,
        @NotNull Duration delay
) {
}
