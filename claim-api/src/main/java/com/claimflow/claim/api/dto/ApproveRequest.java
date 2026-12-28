package com.claimflow.claim.api.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ApproveRequest(
        @NotBlank String actor,
        @NotNull @DecimalMin(value = "0") BigDecimal approvedAmount
) {
}
