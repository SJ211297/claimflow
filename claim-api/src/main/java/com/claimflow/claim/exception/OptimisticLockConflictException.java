package com.claimflow.claim.exception;

/**
 * version 불일치로 UPDATE된 row가 0건일 때. 두 심사자가 동시에 같은 청구를 처리하려 한 경우다.
 */
public class OptimisticLockConflictException extends RuntimeException {

    public OptimisticLockConflictException(String claimNo) {
        super("다른 요청이 먼저 이 청구의 상태를 변경했습니다. 다시 조회 후 시도하세요: " + claimNo);
    }
}
