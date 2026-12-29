package com.claimflow.claim.api.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 길이와 자릿수 제한은 DB 컬럼 크기와 같다. 넘는 값을 DB 오류(500)가 아니라 400으로 거절하기 위함이다. */
public record ApproveRequest(
        @NotBlank @Size(max = 50) String actor,
        @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal approvedAmount
) {
}
