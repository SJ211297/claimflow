package com.claimflow.claim.infrastructure.persistence;

import java.time.LocalDateTime;

import com.claimflow.claim.domain.ClaimTransition;

/** claim_status_history 테이블과 1:1 매핑. 순수 기록용이라 setter만 있으면 충분하다. */
public class ClaimStatusHistoryEntity {

    private Long claimId;
    private String fromStatus;
    private String toStatus;
    private String actor;
    private String reason;
    private LocalDateTime changedAt;

    public ClaimStatusHistoryEntity() {
    }

    public ClaimStatusHistoryEntity(Long claimId, String fromStatus, String toStatus, String actor,
                                     String reason, LocalDateTime changedAt) {
        this.claimId = claimId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.actor = actor;
        this.reason = reason;
        this.changedAt = changedAt;
    }

    public static ClaimStatusHistoryEntity of(Long claimId, ClaimTransition transition) {
        return new ClaimStatusHistoryEntity(
                claimId,
                transition.fromStatus() == null ? null : transition.fromStatus().name(),
                transition.toStatus().name(),
                transition.actor(),
                transition.reason(),
                transition.changedAt()
        );
    }

    public Long getClaimId() {
        return claimId;
    }

    public void setClaimId(Long claimId) {
        this.claimId = claimId;
    }

    public String getFromStatus() {
        return fromStatus;
    }

    public void setFromStatus(String fromStatus) {
        this.fromStatus = fromStatus;
    }

    public String getToStatus() {
        return toStatus;
    }

    public void setToStatus(String toStatus) {
        this.toStatus = toStatus;
    }

    public String getActor() {
        return actor;
    }

    public void setActor(String actor) {
        this.actor = actor;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public LocalDateTime getChangedAt() {
        return changedAt;
    }

    public void setChangedAt(LocalDateTime changedAt) {
        this.changedAt = changedAt;
    }
}
