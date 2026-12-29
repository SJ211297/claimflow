package com.claimflow.claim.domain;

import java.util.Arrays;
import java.util.List;

/**
 * DESIGN.md 4절의 상태 다이어그램에 1:1 대응한다.
 */
public enum ClaimStatus {
    RECEIVED,
    DOC_REQUESTED,
    UNDER_REVIEW,
    APPROVED,
    REJECTED,
    PAID;

    /** 승인이나 부지급이 결정되기 전인지. 이때까지만 병원 서류가 필요하다. */
    public boolean isBeforeDecision() {
        return switch (this) {
            case RECEIVED, DOC_REQUESTED, UNDER_REVIEW -> true;
            case APPROVED, REJECTED, PAID -> false;
        };
    }

    public static List<ClaimStatus> beforeDecision() {
        return Arrays.stream(values()).filter(ClaimStatus::isBeforeDecision).toList();
    }
}
