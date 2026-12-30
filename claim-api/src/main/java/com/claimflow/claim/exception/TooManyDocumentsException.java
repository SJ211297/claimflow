package com.claimflow.claim.exception;

public class TooManyDocumentsException extends RuntimeException {

    public TooManyDocumentsException(int limit) {
        super("청구 한 건에 서류는 %d개까지 낼 수 있습니다.".formatted(limit));
    }
}
