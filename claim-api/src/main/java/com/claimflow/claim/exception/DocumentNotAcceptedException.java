package com.claimflow.claim.exception;

import com.claimflow.claim.domain.ClaimStatus;

public class DocumentNotAcceptedException extends RuntimeException {

    public DocumentNotAcceptedException(ClaimStatus status) {
        super("%s 상태에서는 서류를 제출할 수 없습니다.".formatted(status));
    }
}
