package com.claimflow.claim.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import com.claimflow.claim.exception.InvalidClaimStatusTransitionException;

/**
 * 청구 애그리게잇. 상태는 반드시 이 클래스의 메서드를 통해서만 바뀐다.
 * (CLAUDE.md: "서비스에서 status 필드를 직접 바꾸지 않는다")
 */
public class Claim {

    // DESIGN.md 4절 상태 다이어그램을 그대로 옮긴 허용 전이 표.
    // 여기 없는 전이는 전부 금지된다 (예: REJECTED -> APPROVED).
    private static final Map<ClaimStatus, Set<ClaimStatus>> ALLOWED_TRANSITIONS = new EnumMap<>(ClaimStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(ClaimStatus.RECEIVED, EnumSet.of(ClaimStatus.DOC_REQUESTED, ClaimStatus.UNDER_REVIEW));
        ALLOWED_TRANSITIONS.put(ClaimStatus.DOC_REQUESTED, EnumSet.of(ClaimStatus.UNDER_REVIEW));
        ALLOWED_TRANSITIONS.put(ClaimStatus.UNDER_REVIEW, EnumSet.of(ClaimStatus.APPROVED, ClaimStatus.REJECTED));
        ALLOWED_TRANSITIONS.put(ClaimStatus.APPROVED, EnumSet.of(ClaimStatus.PAID));
        ALLOWED_TRANSITIONS.put(ClaimStatus.REJECTED, EnumSet.noneOf(ClaimStatus.class));
        ALLOWED_TRANSITIONS.put(ClaimStatus.PAID, EnumSet.noneOf(ClaimStatus.class));
    }

    private Long id;
    private final String claimNo;
    private final Long policyId;
    private ClaimStatus status;
    private final BigDecimal claimAmount;
    private BigDecimal approvedAmount;
    private long version;
    private final LocalDateTime createdAt;

    private Claim(Long id, String claimNo, Long policyId, ClaimStatus status,
                   BigDecimal claimAmount, BigDecimal approvedAmount, long version, LocalDateTime createdAt) {
        this.id = id;
        this.claimNo = claimNo;
        this.policyId = policyId;
        this.status = status;
        this.claimAmount = claimAmount;
        this.approvedAmount = approvedAmount;
        this.version = version;
        this.createdAt = createdAt;
    }

    /** 신규 청구 접수. 항상 RECEIVED 상태로 시작한다. */
    public static Claim receive(String claimNo, Long policyId, BigDecimal claimAmount) {
        if (claimAmount == null || claimAmount.signum() <= 0) {
            throw new IllegalArgumentException("청구 금액은 0보다 커야 합니다.");
        }
        return new Claim(null, claimNo, policyId, ClaimStatus.RECEIVED, claimAmount, null, 0L, LocalDateTime.now());
    }

    /** 영속화된 row로부터 애그리게잇을 복원할 때 쓴다. (MyBatis 조회 결과 -> 도메인 변환) */
    public static Claim reconstruct(Long id, String claimNo, Long policyId, ClaimStatus status,
                                     BigDecimal claimAmount, BigDecimal approvedAmount, long version,
                                     LocalDateTime createdAt) {
        return new Claim(id, claimNo, policyId, status, claimAmount, approvedAmount, version, createdAt);
    }

    public ClaimTransition requestDocuments(String actor, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("서류 보완 요청 사유는 필수입니다.");
        }
        return transitionTo(ClaimStatus.DOC_REQUESTED, actor, reason);
    }

    /**
     * 서류가 갖춰져 심사 가능한 상태가 됨. RECEIVED(서류 수신 완료)와 DOC_REQUESTED(보완 완료) 둘 다
     * 여기로 들어오므로, 실제 허용 여부는 ALLOWED_TRANSITIONS가 현재 상태 기준으로 판단한다.
     */
    public ClaimTransition startReview(String actor) {
        return transitionTo(ClaimStatus.UNDER_REVIEW, actor, "서류 확인 완료, 심사 시작");
    }

    public ClaimTransition approve(String actor, BigDecimal approvedAmount) {
        if (approvedAmount == null || approvedAmount.signum() < 0) {
            throw new IllegalArgumentException("승인 금액은 0 이상이어야 합니다.");
        }
        ClaimTransition transition = transitionTo(ClaimStatus.APPROVED, actor, "지급 승인");
        this.approvedAmount = approvedAmount;
        return transition;
    }

    public ClaimTransition reject(String actor, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("부지급 사유는 필수입니다.");
        }
        return transitionTo(ClaimStatus.REJECTED, actor, reason);
    }

    /** APPROVED -> PAID. 지급 정산 배치(3단계)에서 호출할 전이. */
    public ClaimTransition markAsPaid(String actor, String reason) {
        return transitionTo(ClaimStatus.PAID, actor, reason);
    }

    private ClaimTransition transitionTo(ClaimStatus to, String actor, String reason) {
        if (!ALLOWED_TRANSITIONS.getOrDefault(status, EnumSet.noneOf(ClaimStatus.class)).contains(to)) {
            throw new InvalidClaimStatusTransitionException(status, to);
        }
        ClaimStatus from = status;
        this.status = to;
        this.version = this.version + 1;
        return new ClaimTransition(from, to, actor, reason, LocalDateTime.now());
    }

    public void assignId(Long id) {
        this.id = id;
    }

    public Long getId() {
        return id;
    }

    public String getClaimNo() {
        return claimNo;
    }

    public Long getPolicyId() {
        return policyId;
    }

    public ClaimStatus getStatus() {
        return status;
    }

    public BigDecimal getClaimAmount() {
        return claimAmount;
    }

    public BigDecimal getApprovedAmount() {
        return approvedAmount;
    }

    public long getVersion() {
        return version;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
