package com.claimflow.claim.outbox;

/** 처리할 이벤트 1건. version은 이 이벤트를 맡은 워커가 여전히 자신인지 확인하는 데 쓴다. */
public record OutboxEvent(Long id, String requestId, String eventType, String payload, int retryCount, long version) {

    public static final String HOSPITAL_DOCUMENT_REQUESTED = "HOSPITAL_DOCUMENT_REQUESTED";

    /** 맡은 뒤의 이벤트. DB에서 올린 버전과 맞춘다. */
    public OutboxEvent acquired() {
        return new OutboxEvent(id, requestId, eventType, payload, retryCount, version + 1);
    }
}
