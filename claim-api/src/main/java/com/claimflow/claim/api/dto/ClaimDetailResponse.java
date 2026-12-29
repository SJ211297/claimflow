package com.claimflow.claim.api.dto;

import com.claimflow.claim.application.ClaimDetail;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

/**
 * 청구 상세. ClaimResponse의 필드를 그대로 펼치고 고객 정보를 더한다.
 * ClaimResponse에 직접 넣지 않은 이유: 접수 응답은 멱등성 처리를 위해 DB에 저장되므로 개인정보가 섞이면 안 된다.
 */
public record ClaimDetailResponse(@JsonUnwrapped ClaimResponse claim, CustomerResponse customer) {

    public static ClaimDetailResponse from(ClaimDetail detail) {
        return new ClaimDetailResponse(
                ClaimResponse.from(detail.claim()), CustomerResponse.from(detail.customer()));
    }
}
