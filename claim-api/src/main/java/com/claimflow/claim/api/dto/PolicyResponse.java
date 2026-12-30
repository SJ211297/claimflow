package com.claimflow.claim.api.dto;

import java.math.BigDecimal;

import com.claimflow.claim.domain.Policy;

/** @param active 해지된 계약이면 false. 이 계약으로는 청구할 수 없다. */
public record PolicyResponse(Long id, String productCode, BigDecimal coverageAmount, boolean active) {

    public static PolicyResponse from(Policy policy) {
        return new PolicyResponse(policy.id(), policy.productCode(), policy.coverageAmount(), policy.isActive());
    }
}
