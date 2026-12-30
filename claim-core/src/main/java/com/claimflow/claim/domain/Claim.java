package com.claimflow.claim.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.claimflow.claim.exception.ApprovedAmountExceededException;
import com.claimflow.claim.exception.DocumentNotAcceptedException;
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
        ALLOWED_TRANSITIONS.put(ClaimStatus.UNDER_REVIEW, EnumSet.of(ClaimStatus.DOC_REQUESTED, ClaimStatus.APPROVED, ClaimStatus.REJECTED));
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

    /** 승인할 수 있는 최대 금액. */
    public BigDecimal approvalLimit(BigDecimal coverageAmount) {
        return claimAmount.min(coverageAmount);
    }

    /** 지금 상태에서 바꿀 수 있는 상태. */
    public List<ClaimStatus> nextStatuses() {
        return ALLOWED_TRANSITIONS.getOrDefault(status, Set.of()).stream().sorted().toList();
    }

    /**
     * 지급 승인. 승인 금액은 청구 금액과 계약의 보장 한도 중 작은 값까지만 허용한다.
     * 지급할 금액이 0원이면 승인이 아니라 부지급(reject)으로 처리한다.
     */
    public ClaimTransition approve(String actor, BigDecimal approvedAmount, BigDecimal coverageAmount) {
        // 상태부터 확인한다. 이미 끝난 청구에 금액 오류를 알려 주면 호출자가 금액만 고쳐 다시 시도하게 된다.
        ensureCanTransitionTo(ClaimStatus.APPROVED);
        if (approvedAmount == null || approvedAmount.signum() <= 0) {
            throw new IllegalArgumentException("승인 금액은 0보다 커야 합니다.");
        }
        BigDecimal limit = approvalLimit(coverageAmount);
        if (approvedAmount.compareTo(limit) > 0) {
            throw new ApprovedAmountExceededException(limit);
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
        ensureCanTransitionTo(to);
        ClaimStatus from = status;
        this.status = to;
        this.version = this.version + 1;
        return new ClaimTransition(from, to, actor, reason, LocalDateTime.now());
    }

    /** 지금 고객이 서류를 낼 수 있는지. */
    public boolean acceptsCustomerDocument() {
        return status == ClaimStatus.RECEIVED || status == ClaimStatus.DOC_REQUESTED;
    }

    /**
     * 서류 제출. 상태는 바꾸지 않는다. 엉뚱한 서류가 와도 심사로 넘어가지 않게,
     * 심사자가 확인한 뒤 startReview로 넘긴다.
     */
    public ClaimDocument submitDocument(DocumentType docType, DocumentSource source) {
        if (!acceptsCustomerDocument()) {
            throw new DocumentNotAcceptedException(status);
        }
        return new ClaimDocument(id, docType, source, LocalDateTime.now());
    }

    /**
     * 병원이 보낸 서류를 받는다. 늦게 도착할 수 있어 심사 중에도 받는다(고객 제출은 심사 중에 받지 않는다).
     * 심사가 이미 끝난 청구에는 필요 없으므로 빈 값을 돌려준다. 병원 잘못이 아니므로 예외로 다루지 않는다.
     */
    public Optional<ClaimDocument> receiveHospitalDocument(DocumentType docType) {
        if (!status.isBeforeDecision()) {
            return Optional.empty();
        }
        return Optional.of(new ClaimDocument(id, docType, DocumentSource.HOSPITAL, LocalDateTime.now()));
    }

    private void ensureCanTransitionTo(ClaimStatus to) {
        if (!ALLOWED_TRANSITIONS.getOrDefault(status, EnumSet.noneOf(ClaimStatus.class)).contains(to)) {
            throw new InvalidClaimStatusTransitionException(status, to);
        }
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
