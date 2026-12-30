package com.claimflow.claim.api.dto;

import java.time.LocalDateTime;

import com.claimflow.claim.domain.ClaimDocument;

/** 청구 상세에 함께 보여 주는 서류 1건. */
public record SubmittedDocument(String docType, String source, LocalDateTime receivedAt) {

    static SubmittedDocument from(ClaimDocument document) {
        return new SubmittedDocument(document.docType().name(), document.source().name(), document.receivedAt());
    }
}
