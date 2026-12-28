package com.claimflow.claim.api.dto;

import jakarta.validation.constraints.NotBlank;

public record StartReviewRequest(
        @NotBlank String actor
) {
}
