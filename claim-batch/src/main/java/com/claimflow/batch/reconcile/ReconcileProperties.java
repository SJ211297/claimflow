package com.claimflow.batch.reconcile;

import java.time.Duration;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("reconcile")
public record ReconcileProperties(
        @Min(1) int batchSize,
        @NotNull Duration missingAfter,
        @NotNull Duration overdueAfter,
        @Min(0) int maxRevivals
) {
}
