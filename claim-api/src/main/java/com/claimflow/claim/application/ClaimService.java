package com.claimflow.claim.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimRepository;
import com.claimflow.claim.domain.ClaimTransition;
import com.claimflow.claim.domain.Policy;
import com.claimflow.claim.exception.ClaimNotFoundException;
import com.claimflow.claim.exception.OptimisticLockConflictException;
import com.claimflow.claim.exception.PolicyNotActiveException;
import com.claimflow.claim.exception.PolicyNotFoundException;
import com.claimflow.claim.infrastructure.persistence.ClaimStatusHistoryEntity;
import com.claimflow.claim.infrastructure.persistence.ClaimStatusHistoryMapper;
import com.claimflow.claim.infrastructure.persistence.PolicyMapper;

@Service
public class ClaimService {

    // claim_no 충돌(생일 문제로 극히 드묾)이 나면 번호를 새로 뽑아 재시도한다. 무한 루프 방지용 상한.
    // 같은 트랜잭션에서 재시도해도 되는 이유: Oracle은 실패한 INSERT 문장만 롤백하고 트랜잭션은 유지한다.
    // (PostgreSQL은 트랜잭션 전체가 중단되므로 DB를 바꾸면 이 재시도도 바꿔야 한다.)
    private static final int MAX_CLAIM_NO_RETRY = 3;

    private final ClaimRepository claimRepository;
    private final ClaimStatusHistoryMapper claimStatusHistoryMapper;
    private final PolicyMapper policyMapper;
    private final ClaimNoGenerator claimNoGenerator;

    public ClaimService(ClaimRepository claimRepository,
                         ClaimStatusHistoryMapper claimStatusHistoryMapper,
                         PolicyMapper policyMapper,
                         ClaimNoGenerator claimNoGenerator) {
        this.claimRepository = claimRepository;
        this.claimStatusHistoryMapper = claimStatusHistoryMapper;
        this.policyMapper = policyMapper;
        this.claimNoGenerator = claimNoGenerator;
    }

    @Transactional
    public Claim createClaim(Long policyId, BigDecimal claimAmount) {
        // FK 위반을 500으로 흘리지 않고, 호출자가 원인을 알 수 있게 먼저 확인한다. FK 제약은 최종 안전장치로 남는다.
        // 청구 금액이 보장 한도를 넘어도 접수한다. 한도까지는 지급받을 수 있어야 하므로 승인할 때 제한한다.
        if (!loadPolicyOrThrow(policyId).isActive()) {
            throw new PolicyNotActiveException(policyId);
        }
        for (int attempt = 1; attempt <= MAX_CLAIM_NO_RETRY; attempt++) {
            Claim claim = Claim.receive(claimNoGenerator.next(), policyId, claimAmount);
            try {
                claimRepository.save(claim);
                recordInitialHistory(claim);
                return claim;
            } catch (DuplicateKeyException e) {
                if (attempt == MAX_CLAIM_NO_RETRY) {
                    throw e;
                }
            }
        }
        throw new IllegalStateException("청구 번호 생성에 실패했습니다.");
    }

    @Transactional(readOnly = true)
    public Claim getClaim(String claimNo) {
        return loadOrThrow(claimNo);
    }

    @Transactional
    public Claim requestDocuments(String claimNo, String actor, String reason) {
        return applyTransition(claimNo, claim -> claim.requestDocuments(actor, reason));
    }

    @Transactional
    public Claim startReview(String claimNo, String actor) {
        return applyTransition(claimNo, claim -> claim.startReview(actor));
    }

    @Transactional
    public Claim approve(String claimNo, String actor, BigDecimal approvedAmount) {
        return applyTransition(claimNo, claim -> claim.approve(
                actor, approvedAmount, loadPolicyOrThrow(claim.getPolicyId()).coverageAmount()));
    }

    @Transactional
    public Claim reject(String claimNo, String actor, String reason) {
        return applyTransition(claimNo, claim -> claim.reject(actor, reason));
    }

    private Claim applyTransition(String claimNo, java.util.function.Function<Claim, ClaimTransition> transitionFn) {
        Claim claim = loadOrThrow(claimNo);
        long expectedVersion = claim.getVersion();
        ClaimTransition transition = transitionFn.apply(claim);

        int updated = claimRepository.updateStatus(claim, expectedVersion);
        if (updated == 0) {
            throw new OptimisticLockConflictException(claimNo);
        }
        claimStatusHistoryMapper.insert(toHistoryEntity(claim.getId(), transition));
        return claim;
    }

    private void recordInitialHistory(Claim claim) {
        ClaimTransition initial = new ClaimTransition(null, claim.getStatus(), "SYSTEM", "청구 접수", LocalDateTime.now());
        claimStatusHistoryMapper.insert(toHistoryEntity(claim.getId(), initial));
    }

    private Policy loadPolicyOrThrow(Long policyId) {
        return policyMapper.findById(policyId).orElseThrow(() -> new PolicyNotFoundException(policyId));
    }

    private Claim loadOrThrow(String claimNo) {
        return claimRepository.findByClaimNo(claimNo).orElseThrow(() -> new ClaimNotFoundException(claimNo));
    }

    private ClaimStatusHistoryEntity toHistoryEntity(Long claimId, ClaimTransition transition) {
        return new ClaimStatusHistoryEntity(
                claimId,
                transition.fromStatus() == null ? null : transition.fromStatus().name(),
                transition.toStatus().name(),
                transition.actor(),
                transition.reason(),
                transition.changedAt()
        );
    }
}
