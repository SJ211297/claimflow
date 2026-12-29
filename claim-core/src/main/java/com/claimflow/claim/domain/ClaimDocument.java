package com.claimflow.claim.domain;

import java.time.LocalDateTime;

/** 청구에 제출된 서류 1건. 상태 확인을 건너뛰지 않도록 Claim.submitDocument로 만든다. */
public record ClaimDocument(
        Long claimId,
        DocumentType docType,
        DocumentSource source,
        LocalDateTime receivedAt
) {
}
