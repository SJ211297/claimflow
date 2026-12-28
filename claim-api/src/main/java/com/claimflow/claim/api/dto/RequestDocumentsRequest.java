package com.claimflow.claim.api.dto;

import jakarta.validation.constraints.NotBlank;

public record RequestDocumentsRequest(
        @NotBlank String actor,
        @NotBlank String reason
) {
}
