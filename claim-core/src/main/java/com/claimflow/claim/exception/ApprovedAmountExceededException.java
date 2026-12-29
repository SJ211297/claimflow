package com.claimflow.claim.exception;

import java.math.BigDecimal;

public class ApprovedAmountExceededException extends RuntimeException {

    public ApprovedAmountExceededException(BigDecimal limit) {
        super("승인 금액은 청구 금액과 보장 한도 중 작은 값(%s원)을 넘을 수 없습니다.".formatted(limit.toPlainString()));
    }
}
