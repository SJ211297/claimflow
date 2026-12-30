package com.claimflow.claim.application;

import java.math.BigDecimal;

/** 심사자가 판단하는 데 필요한 정보. @param approvalLimit 승인할 수 있는 최대 금액 */
public record ReviewDetail(ClaimDetail detail, BigDecimal approvalLimit) {
}
