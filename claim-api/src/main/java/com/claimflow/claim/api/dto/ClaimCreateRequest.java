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
}
