package com.claimflow.claim.domain;

import java.time.LocalDateTime;

/**
 * Claim의 상태 전이 1건. claim_status_history 테이블에 그대로 적재된다.
 * fromStatus가 null이면 "최초 접수" 기록이다.
 */
public record ClaimTransition(
        ClaimStatus fromStatus,
        ClaimStatus toStatus,
        String actor,
        String reason,
        LocalDateTime changedAt
) {
}
