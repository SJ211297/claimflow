package com.claimflow.claim.exception;

public class ClaimNotFoundException extends RuntimeException {

    public ClaimNotFoundException(String claimNo) {
        super("청구를 찾을 수 없습니다: " + claimNo);
    }
}
