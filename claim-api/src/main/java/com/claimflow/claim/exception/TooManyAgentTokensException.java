package com.claimflow.claim.exception;

public class TooManyAgentTokensException extends RuntimeException {

    public TooManyAgentTokensException(int limit) {
        super("토큰은 %d개까지 만들 수 있습니다. 쓰지 않는 토큰을 폐기해 주세요.".formatted(limit));
    }
}
