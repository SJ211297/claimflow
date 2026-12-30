package com.claimflow.claim.exception;

public class AgentTokenNotFoundException extends RuntimeException {

    public AgentTokenNotFoundException() {
        super("토큰을 찾을 수 없습니다.");
    }
}
