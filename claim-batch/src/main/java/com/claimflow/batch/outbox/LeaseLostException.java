package com.claimflow.batch.outbox;

/** 맡은 시간이 지나 다른 워커가 이벤트를 가져간 경우. 이 워커의 결과는 버린다. */
public class LeaseLostException extends RuntimeException {

    public LeaseLostException(Long eventId) {
        super("다른 워커가 이벤트를 가져갔습니다: " + eventId);
    }
}
