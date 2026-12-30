package com.claimflow.claim.domain;

import java.math.BigDecimal;

/** 청구 접수와 승인 판단에 필요한 계약 정보. 이 서비스에서는 계약을 조회만 한다. */
public record Policy(Long id, Long customerId, String productCode, String status, BigDecimal coverageAmount) {

    public boolean isOwnedBy(Long customerId) {
        return this.customerId.equals(customerId);
    }

    public boolean isActive() {
        return "ACTIVE".equals(status);
    }
}
