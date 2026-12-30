package com.claimflow.agent;

/** 조회하지 못한 이유. 메시지는 AI가 고객에게 그대로 설명할 수 있는 문장이어야 한다. */
public class ClaimApiException extends RuntimeException {

    public ClaimApiException(String message) {
        super(message);
    }
}
