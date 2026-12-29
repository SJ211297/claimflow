package com.claimflow.claim.domain;

/**
 * DESIGN.md 4절의 상태 다이어그램에 1:1 대응한다.
 */
public enum ClaimStatus {
    RECEIVED,
    DOC_REQUESTED,
    UNDER_REVIEW,
    APPROVED,
    REJECTED,
    PAID
}
