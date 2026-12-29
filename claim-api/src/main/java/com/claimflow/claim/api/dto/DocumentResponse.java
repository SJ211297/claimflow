package com.claimflow.claim.api.dto;

import java.time.LocalDateTime;

import com.claimflow.claim.domain.ClaimDocument;

public record DocumentResponse(
        String claimNo,
        String docType,
        String source,
        LocalDateTime receivedAt
) {

    public static DocumentResponse of(String claimNo, ClaimDocument document) {
        return new DocumentResponse(claimNo, document.docType().name(), document.source().name(),
                document.receivedAt());
    }
}
