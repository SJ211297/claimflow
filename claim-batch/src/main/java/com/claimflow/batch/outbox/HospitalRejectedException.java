package com.claimflow.batch.outbox;

/** 요청 자체가 잘못되어 다시 보내도 같은 결과가 나오는 경우. 재시도하지 않는다. */
public class HospitalRejectedException extends RuntimeException {

    public HospitalRejectedException(String message, Throwable cause) {
        super(message, cause);
    }
}
