package com.claimflow.claim.infrastructure.persistence;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * claim 테이블과 1:1 매핑되는 순수 데이터 객체. MyBatis resultMap/파라미터 바인딩 전용이며
 * 비즈니스 규칙은 담지 않는다 (규칙은 domain.Claim에만 있다).
 */
public class ClaimEntity {

    private Long id;
    private String claimNo;
    private Long policyId;
    private String status;
    private BigDecimal claimAmount;
    private BigDecimal approvedAmount;
    private long version;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getClaimNo() {
        return claimNo;
    }

    public void setClaimNo(String claimNo) {
        this.claimNo = claimNo;
    }

    public Long getPolicyId() {
        return policyId;
    }

    public void setPolicyId(Long policyId) {
        this.policyId = policyId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public BigDecimal getClaimAmount() {
        return claimAmount;
    }

    public void setClaimAmount(BigDecimal claimAmount) {
        this.claimAmount = claimAmount;
    }

    public BigDecimal getApprovedAmount() {
        return approvedAmount;
    }

    public void setApprovedAmount(BigDecimal approvedAmount) {
        this.approvedAmount = approvedAmount;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
