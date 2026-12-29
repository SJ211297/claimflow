package com.claimflow.claim.outbox;

/** 이벤트를 포기한 이유. */
public enum OutboxFailureType {
    /** 일시적인 오류가 계속되어 재시도 횟수를 다 썼다. 나중에 다시 시도하면 성공할 수 있다. */
    EXHAUSTED,
    /** 요청 자체가 잘못되어 상대가 거절했다. 다시 보내도 같으므로 사람이 확인해야 한다. */
    REJECTED
}
