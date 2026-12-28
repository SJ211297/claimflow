package com.claimflow.claim.api.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record ClaimCreateRequest(
        @NotNull Long policyId,
        @NotNull @DecimalMin(value = "0.01") BigDecimal claimAmount
) {
}
