package com.claimflow.claim.api.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** 길이와 자릿수 제한은 DB 컬럼 크기와 같다. 넘는 값을 DB 오류(500)가 아니라 400으로 거절하기 위함이다. */
public record ClaimCreateRequest(
        @NotNull Long policyId,
        @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal claimAmount
) {

    /** 같은 요청인지 비교할 때 쓰는 값. 500000과 500000.00은 같은 금액이므로 표기를 통일한다. */
    public String canonicalContent() {
        return policyId + "|" + claimAmount.stripTrailingZeros().toPlainString();
    }
}
