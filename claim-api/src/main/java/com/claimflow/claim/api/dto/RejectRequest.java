package com.claimflow.claim.api.dto;

import jakarta.validation.constraints.NotBlank;

public record RejectRequest(
        @NotBlank String actor,
        @NotBlank String reason
) {
}
