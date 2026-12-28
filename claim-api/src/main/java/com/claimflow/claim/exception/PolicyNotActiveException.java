package com.claimflow.claim.exception;

public class PolicyNotActiveException extends RuntimeException {

    public PolicyNotActiveException(Long policyId) {
        super("유효하지 않은 계약으로는 청구할 수 없습니다: " + policyId);
    }
}
