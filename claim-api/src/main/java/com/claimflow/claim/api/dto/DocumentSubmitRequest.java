package com.claimflow.claim.api.dto;

import com.claimflow.claim.domain.DocumentType;

import jakarta.validation.constraints.NotNull;

public record DocumentSubmitRequest(
        @NotNull DocumentType docType
) {
}
