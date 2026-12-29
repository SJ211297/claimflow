package com.claimflow.claim.api.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.claimflow.claim.domain.Claim;

public record ClaimResponse(
        String claimNo,
        Long policyId,
        String status,
        BigDecimal claimAmount,
        BigDecimal approvedAmount,
        LocalDateTime createdAt
) {
    public static ClaimResponse from(Claim claim) {
        return new ClaimResponse(
                claim.getClaimNo(),
                claim.getPolicyId(),
                claim.getStatus().name(),
                claim.getClaimAmount(),
                claim.getApprovedAmount(),
                claim.getCreatedAt()
        );
    }
}
