package com.claimflow.claim.exception;

import com.claimflow.claim.domain.ClaimStatus;

public class InvalidClaimStatusTransitionException extends RuntimeException {

    public InvalidClaimStatusTransitionException(ClaimStatus from, ClaimStatus to) {
        super("%s 상태에서 %s(으)로 전이할 수 없습니다.".formatted(from, to));
    }
}
