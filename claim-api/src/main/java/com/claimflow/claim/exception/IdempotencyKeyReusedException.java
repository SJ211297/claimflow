package com.claimflow.claim.exception;

/** 같은 Idempotency-Key로 내용이 다른 요청이 온 경우. 처음 결과를 돌려주면 호출자가 잘못 알게 되므로 거절한다. */
public class IdempotencyKeyReusedException extends RuntimeException {

    public IdempotencyKeyReusedException() {
        super("이미 다른 내용의 요청에 사용한 Idempotency-Key입니다.");
    }
}
