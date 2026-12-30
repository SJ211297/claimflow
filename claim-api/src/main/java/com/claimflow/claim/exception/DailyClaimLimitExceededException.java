package com.claimflow.claim.exception;

public class DailyClaimLimitExceededException extends RuntimeException {

    public DailyClaimLimitExceededException(int limit) {
        super("하루에 접수할 수 있는 %d건을 넘었습니다. 내일 다시 시도해 주세요.".formatted(limit));
    }
}
