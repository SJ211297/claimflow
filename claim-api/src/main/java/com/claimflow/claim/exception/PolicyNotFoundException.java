package com.claimflow.claim.exception;

public class PolicyNotFoundException extends RuntimeException {

    public PolicyNotFoundException(Long policyId) {
        super("계약을 찾을 수 없습니다: " + policyId);
    }
}
