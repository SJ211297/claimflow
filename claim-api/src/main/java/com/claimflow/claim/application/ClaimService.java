package com.claimflow.claim.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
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
import com.claimflow.claim.exception.DailyClaimLimitExceededException;
import com.claimflow.claim.exception.OptimisticLockConflictException;
import com.claimflow.claim.exception.PolicyNotActiveException;
import com.claimflow.claim.exception.PolicyNotFoundException;
import com.claimflow.claim.exception.TooManyDocumentsException;
import com.claimflow.claim.infrastructure.persistence.ClaimDocumentMapper;
import com.claimflow.claim.infrastructure.persistence.ClaimStatusHistoryEntity;
import com.claimflow.claim.infrastructure.persistence.ClaimStatusHistoryMapper;
import com.claimflow.claim.infrastructure.persistence.CustomerRepository;
import com.claimflow.claim.infrastructure.persistence.PolicyMapper;
import com.claimflow.claim.outbox.HospitalDocumentOutbox;
import com.claimflow.common.audit.AuditTarget;
import com.claimflow.common.audit.Audited;

@Service
public class ClaimService {

    private static final int MAX_DOCUMENTS = 20;

    private final ClaimRepository claimRepository;
    private final ClaimStatusHistoryMapper claimStatusHistoryMapper;
    private final ClaimDocumentMapper claimDocumentMapper;
    private final PolicyMapper policyMapper;
    private final CustomerRepository customerRepository;
    private final ClaimNoGenerator claimNoGenerator;
    private final HospitalDocumentOutbox hospitalDocumentOutbox;
    private final int dailyLimit;

    public ClaimService(ClaimRepository claimRepository,
                         ClaimStatusHistoryMapper claimStatusHistoryMapper,
                         ClaimDocumentMapper claimDocumentMapper,
                         PolicyMapper policyMapper,
                         CustomerRepository customerRepository,
                         ClaimNoGenerator claimNoGenerator,
                         HospitalDocumentOutbox hospitalDocumentOutbox,
                         @Value("${claim.daily-limit-per-customer}") int dailyLimit) {
        this.claimRepository = claimRepository;
        this.claimStatusHistoryMapper = claimStatusHistoryMapper;
        this.claimDocumentMapper = claimDocumentMapper;
        this.policyMapper = policyMapper;
        this.customerRepository = customerRepository;
        this.claimNoGenerator = claimNoGenerator;
        this.hospitalDocumentOutbox = hospitalDocumentOutbox;
        this.dailyLimit = dailyLimit;
    }

    @Transactional
    public Claim createClaim(Long customerId, Long policyId, BigDecimal claimAmount) {
        // FK 위반을 500으로 흘리지 않고, 호출자가 원인을 알 수 있게 먼저 확인한다. FK 제약은 최종 안전장치로 남는다.
        // 청구 금액이 보장 한도를 넘어도 접수한다. 한도까지는 지급받을 수 있어야 하므로 승인할 때 제한한다.
        Policy policy = loadPolicyOrThrow(policyId);
        // 남의 계약은 권한 오류가 아니라 없는 계약으로 답한다. 번호를 바꿔 가며 무엇이 있는지 알아낼 수 없게 하기 위함이다.
        if (!policy.isOwnedBy(customerId)) {
            throw new PolicyNotFoundException(policyId);
        }
        if (!policy.isActive()) {
            throw new PolicyNotActiveException(policyId);
        }
        ensureWithinDailyLimit(customerId);
        Claim claim = Claim.receive(claimNoGenerator.next(), policyId, claimAmount);
        claimRepository.save(claim);
        recordInitialHistory(claim);
        hospitalDocumentOutbox.requestDiagnosis(claim);
        return claim;
    }

    @Transactional(readOnly = true)
    public List<Policy> findOwnPolicies(Long customerId) {
        return policyMapper.findByCustomerId(customerId);
    }

    /** 고객 본인의 청구를 최근 것부터 조회한다. 다음 페이지가 있는지 알 수 있게 size보다 1건 더 돌려준다. */
    @Audited(action = "LIST_OWN_CLAIMS")
    @Transactional(readOnly = true)
    public List<Claim> findOwnPageWithOneMore(Long customerId, int page, int size) {
        return claimRepository.findByCustomerId(customerId, (long) page * size, size + 1);
    }

    /** 고객이 본인 청구를 조회한다. */
    @Audited(action = "VIEW_OWN_CLAIM")
    @Transactional(readOnly = true)
    public ClaimDetail getOwnClaimDetail(Long customerId, @AuditTarget String claimNo) {
        return detailOf(loadOwnOrThrow(customerId, claimNo));
    }

    /** 심사자가 청구를 조회한다. 고객 정보가 함께 나가므로 누가 봤는지 남긴다. */
    @Audited(action = "VIEW_CLAIM")
    @Transactional(readOnly = true)
    public ReviewDetail getReviewDetail(@AuditTarget String claimNo) {
        Claim claim = loadOrThrow(claimNo);
        return new ReviewDetail(
                detailOf(claim),
                claim.approvalLimit(loadPolicyOrThrow(claim.getPolicyId()).coverageAmount()));
    }

    private ClaimDetail detailOf(Claim claim) {
        // 계약에는 고객이 반드시 있다(NOT NULL, FK). 없다면 데이터가 깨진 것이므로 500이 맞다.
        return new ClaimDetail(
                claim,
                customerRepository.findByPolicyId(claim.getPolicyId()).orElseThrow(),
                claimDocumentMapper.findByClaimId(claim.getId()),
                claimStatusHistoryMapper.findByClaimId(claim.getId()));
    }

    /** 다음 페이지가 있는지 알 수 있게 size보다 1건 더 돌려준다. */
    @Transactional(readOnly = true)
    public List<Claim> findPageWithOneMore(ClaimStatus status, int page, int size) {
        return claimRepository.findByStatus(status, (long) page * size, size + 1);
    }

    @Transactional
    public ClaimDocument submitDocument(Long customerId, String claimNo, DocumentType docType) {
        Claim claim = loadOwnOrThrow(customerId, claimNo);
        ClaimDocument document = claim.submitDocument(docType, DocumentSource.CUSTOMER);
        if (claimDocumentMapper.findByClaimId(claim.getId()).size() >= MAX_DOCUMENTS) {
            throw new TooManyDocumentsException(MAX_DOCUMENTS);
        }
        claimDocumentMapper.insert(document);
        return document;
    }

    @Audited(action = "REQUEST_DOCUMENTS")
    @Transactional
    public Claim requestDocuments(@AuditTarget String claimNo, String actor, String reason) {
        return applyTransition(claimNo, claim -> claim.requestDocuments(actor, reason));
    }

    @Audited(action = "START_REVIEW")
    @Transactional
    public Claim startReview(@AuditTarget String claimNo, String actor) {
        return applyTransition(claimNo, claim -> claim.startReview(actor));
    }

    @Audited(action = "APPROVE_CLAIM")
    @Transactional
    public Claim approve(@AuditTarget String claimNo, String actor, BigDecimal approvedAmount) {
        return applyTransition(claimNo, claim -> claim.approve(
                actor, approvedAmount, loadPolicyOrThrow(claim.getPolicyId()).coverageAmount()));
    }

    @Audited(action = "REJECT_CLAIM")
    @Transactional
    public Claim reject(@AuditTarget String claimNo, String actor, String reason) {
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
        claimStatusHistoryMapper.insert(ClaimStatusHistoryEntity.of(claim.getId(), transition));
        return claim;
    }

    /** 동시에 접수하면 한두 건 넘을 수 있다. 무한히 쌓이는 것만 막으면 되므로 잠그지 않는다. */
    private void ensureWithinDailyLimit(Long customerId) {
        if (dailyLimit > 0
                && claimRepository.countByCustomerIdSince(customerId, LocalDate.now().atStartOfDay()) >= dailyLimit) {
            throw new DailyClaimLimitExceededException(dailyLimit);
        }
    }

    private void recordInitialHistory(Claim claim) {
        ClaimTransition initial = new ClaimTransition(null, claim.getStatus(), "SYSTEM", "청구 접수", LocalDateTime.now());
        claimStatusHistoryMapper.insert(ClaimStatusHistoryEntity.of(claim.getId(), initial));
    }

    private Policy loadPolicyOrThrow(Long policyId) {
        return policyMapper.findById(policyId).orElseThrow(() -> new PolicyNotFoundException(policyId));
    }

    /** 청구 번호는 차례대로 늘어나 추측하기 쉽다. 남의 청구도 없는 청구와 똑같이 답한다. */
    private Claim loadOwnOrThrow(Long customerId, String claimNo) {
        Claim claim = loadOrThrow(claimNo);
        if (!loadPolicyOrThrow(claim.getPolicyId()).isOwnedBy(customerId)) {
            throw new ClaimNotFoundException(claimNo);
        }
        return claim;
    }

    private Claim loadOrThrow(String claimNo) {
        return claimRepository.findByClaimNo(claimNo).orElseThrow(() -> new ClaimNotFoundException(claimNo));
    }
}
