package com.claimflow.claim.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 길이와 자릿수 제한은 DB 컬럼 크기와 같다. 넘는 값을 DB 오류(500)가 아니라 400으로 거절하기 위함이다. */
public record RequestDocumentsRequest(
        @NotBlank @Size(max = 50) String actor,
        @NotBlank @Size(max = 500) String reason
) {
}
