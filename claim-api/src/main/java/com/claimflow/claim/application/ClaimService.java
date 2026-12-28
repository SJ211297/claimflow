package com.claimflow.claim.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimDocument;
import com.claimflow.claim.domain.ClaimRepository;
import com.claimflow.claim.domain.ClaimStatus;
import com.claimflow.claim.domain.ClaimTransition;
import com.claimflow.claim.domain.DocumentSource;
import com.claimflow.claim.domain.DocumentType;
import com.claimflow.claim.domain.Policy;
import com.claimflow.claim.exception.ClaimNotFoundException;
import com.claimflow.claim.exception.OptimisticLockConflictException;
import com.claimflow.claim.exception.PolicyNotActiveException;
import com.claimflow.claim.exception.PolicyNotFoundException;
import com.claimflow.claim.infrastructure.persistence.ClaimDocumentMapper;
import com.claimflow.claim.infrastructure.persistence.ClaimStatusHistoryEntity;
import com.claimflow.claim.infrastructure.persistence.ClaimStatusHistoryMapper;
import com.claimflow.claim.infrastructure.persistence.PolicyMapper;

@Service
public class ClaimService {

    private final ClaimRepository claimRepository;
    private final ClaimStatusHistoryMapper claimStatusHistoryMapper;
    private final ClaimDocumentMapper claimDocumentMapper;
    private final PolicyMapper policyMapper;
    private final ClaimNoGenerator claimNoGenerator;

    public ClaimService(ClaimRepository claimRepository,
                         ClaimStatusHistoryMapper claimStatusHistoryMapper,
                         ClaimDocumentMapper claimDocumentMapper,
                         PolicyMapper policyMapper,
                         ClaimNoGenerator claimNoGenerator) {
        this.claimRepository = claimRepository;
        this.claimStatusHistoryMapper = claimStatusHistoryMapper;
        this.claimDocumentMapper = claimDocumentMapper;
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
        Claim claim = Claim.receive(claimNoGenerator.next(), policyId, claimAmount);
        claimRepository.save(claim);
        recordInitialHistory(claim);
        return claim;
    }

    @Transactional(readOnly = true)
    public Claim getClaim(String claimNo) {
        return loadOrThrow(claimNo);
    }

    /** 다음 페이지가 있는지 알 수 있게 size보다 1건 더 돌려준다. */
    @Transactional(readOnly = true)
    public List<Claim> findPageWithOneMore(ClaimStatus status, int page, int size) {
        return claimRepository.findByStatus(status, (long) page * size, size + 1);
    }

    @Transactional
    public ClaimDocument submitDocument(String claimNo, DocumentType docType) {
        ClaimDocument document = loadOrThrow(claimNo).submitDocument(docType, DocumentSource.CUSTOMER);
        claimDocumentMapper.insert(document);
        return document;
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
