package com.claimflow.claim.demo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.claimflow.claim.application.ClaimNoGenerator;
import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimDocument;
import com.claimflow.claim.domain.ClaimRepository;
import com.claimflow.claim.domain.ClaimStatus;
import com.claimflow.claim.domain.ClaimTransition;
import com.claimflow.claim.domain.DocumentSource;
import com.claimflow.claim.domain.DocumentType;
import com.claimflow.claim.domain.Policy;
import com.claimflow.claim.infrastructure.persistence.ClaimDocumentMapper;
import com.claimflow.claim.infrastructure.persistence.ClaimStatusHistoryEntity;
import com.claimflow.claim.infrastructure.persistence.ClaimStatusHistoryMapper;
import com.claimflow.claim.infrastructure.persistence.PolicyMapper;

/**
 * 여러 상태의 더미 청구를 만든다. 상태를 SQL로 직접 넣지 않고 Claim의 메서드로 바꿔서,
 * 실제로 생길 수 없는 상태나 금액이 데모에 섞이지 않게 한다. 시각만 과거로 옮긴다.
 */
@Component
@Profile("demo")
class DemoClaimWriter {

    // 화면에서 직접 처리한 것(reviewer1)과 구분되도록 다른 심사자의 이름으로 남긴다.
    private static final String REVIEWER = "reviewer2";

    private static final long[] AMOUNTS =
            {184_300, 520_000, 1_284_300, 78_000, 3_450_000, 246_800, 960_000, 12_700_000};

    private final ClaimRepository claimRepository;
    private final ClaimStatusHistoryMapper historyMapper;
    private final ClaimDocumentMapper documentMapper;
    private final PolicyMapper policyMapper;
    private final DemoDataMapper demoDataMapper;
    private final ClaimNoGenerator claimNoGenerator;

    DemoClaimWriter(ClaimRepository claimRepository, ClaimStatusHistoryMapper historyMapper,
                    ClaimDocumentMapper documentMapper, PolicyMapper policyMapper,
                    DemoDataMapper demoDataMapper, ClaimNoGenerator claimNoGenerator) {
        this.claimRepository = claimRepository;
        this.historyMapper = historyMapper;
        this.documentMapper = documentMapper;
        this.policyMapper = policyMapper;
        this.demoDataMapper = demoDataMapper;
        this.claimNoGenerator = claimNoGenerator;
    }

    /** 만들 청구 한 건. */
    record Plan(ClaimStatus status, long amount, LocalDateTime createdAt) {
    }

    void writeAll(LocalDateTime now) {
        List<Policy> policies = demoDataMapper.findActivePolicyIds().stream()
                .map(id -> policyMapper.findById(id).orElseThrow()).toList();
        List<Plan> plans = plans(now);
        for (int i = 0; i < plans.size(); i++) {
            write(plans.get(i), policies.get(i % policies.size()), i);
        }
    }

    static List<Plan> plans(LocalDateTime now) {
        List<Plan> plans = new ArrayList<>();
        add(plans, now, ClaimStatus.PAID, 6, 9);
        add(plans, now, ClaimStatus.REJECTED, 4, 6);
        add(plans, now, ClaimStatus.APPROVED, 4, 2);
        // 한 페이지(20건)를 넘겨 다음 페이지도 볼 수 있게 한다.
        add(plans, now, ClaimStatus.UNDER_REVIEW, 23, 1);
        add(plans, now, ClaimStatus.DOC_REQUESTED, 4, 1);
        add(plans, now, ClaimStatus.RECEIVED, 5, 0);
        // 보장 한도(5천만 원, 1억 원)보다 큰 청구. 승인할 수 있는 금액이 한도로 제한되는 것을 볼 수 있다.
        plans.add(new Plan(ClaimStatus.UNDER_REVIEW, 120_000_000, now.minusDays(7)));
        // 심사 목록은 id 순이므로 먼저 접수된 것부터 저장한다.
        plans.sort(Comparator.comparing(Plan::createdAt));
        return plans;
    }

    /** 가장 최근 것이 latestDaysAgo일 전이고, 다섯 건마다 하루씩 더 오래된 청구를 만든다. */
    private static void add(List<Plan> plans, LocalDateTime now, ClaimStatus status, int count, int latestDaysAgo) {
        for (int i = 0; i < count; i++) {
            LocalDateTime createdAt = now.minusDays(latestDaysAgo + i / 5).minusMinutes(17L + i * 23L);
            plans.add(new Plan(status, AMOUNTS[i % AMOUNTS.length], createdAt));
        }
    }

    private void write(Plan plan, Policy policy, int index) {
        LocalDateTime createdAt = plan.createdAt();
        Claim claim = Claim.reconstruct(null, claimNoGenerator.next(createdAt.toLocalDate()), policy.id(),
                ClaimStatus.RECEIVED, BigDecimal.valueOf(plan.amount()), null, 0L, createdAt);
        claimRepository.save(claim);
        saveHistory(claim, new ClaimTransition(null, ClaimStatus.RECEIVED, "SYSTEM", "청구 접수", createdAt));
        saveDocument(claim.submitDocument(DocumentType.RECEIPT, DocumentSource.CUSTOMER), createdAt.plusMinutes(5));

        List<ClaimTransition> transitions = advance(claim, policy, plan.status(), index);
        if (!transitions.isEmpty()) {
            // 심사로 넘어갔다면 그 전에 병원 진단서가 도착한 것이다.
            saveDocument(new ClaimDocument(claim.getId(), DocumentType.DIAGNOSIS, DocumentSource.HOSPITAL, null),
                    createdAt.plusHours(1));
            claimRepository.updateStatus(claim, 0L);
        }
        // 접수한 지 하루가 지난 청구만 처리되어 있으므로, 이력의 시각이 미래가 되지 않는다.
        LocalDateTime changedAt = createdAt;
        for (ClaimTransition t : transitions) {
            changedAt = changedAt.plusHours(5);
            saveHistory(claim, new ClaimTransition(t.fromStatus(), t.toStatus(), t.actor(), t.reason(), changedAt));
        }
        if (claim.getStatus() == ClaimStatus.PAID) {
            demoDataMapper.insertPayment(claim.getId(), claim.getApprovedAmount(), changedAt);
        }
    }

    private static List<ClaimTransition> advance(Claim claim, Policy policy, ClaimStatus goal, int index) {
        List<ClaimTransition> done = new ArrayList<>();
        if (goal == ClaimStatus.RECEIVED) {
            return done;
        }
        done.add(claim.startReview(REVIEWER));
        switch (goal) {
            case DOC_REQUESTED -> done.add(claim.requestDocuments(REVIEWER, index % 2 == 0
                    ? "입원 기간을 확인할 수 있는 서류가 필요합니다." : "영수증의 진료 날짜가 보이지 않습니다. 다시 제출해 주세요."));
            case REJECTED -> done.add(claim.reject(REVIEWER, index % 2 == 0
                    ? "보장하지 않는 진료 항목입니다." : "같은 진료에 대해 이미 지급된 청구가 있습니다."));
            case APPROVED, PAID -> {
                done.add(claim.approve(REVIEWER, claim.approvalLimit(policy.coverageAmount()), policy.coverageAmount()));
                if (goal == ClaimStatus.PAID) {
                    done.add(claim.markAsPaid("BATCH", "지급 정산 배치"));
                }
            }
            default -> { }
        }
        return done;
    }

    private void saveHistory(Claim claim, ClaimTransition transition) {
        historyMapper.insert(ClaimStatusHistoryEntity.of(claim.getId(), transition));
    }

    private void saveDocument(ClaimDocument document, LocalDateTime receivedAt) {
        documentMapper.insert(new ClaimDocument(document.claimId(), document.docType(), document.source(), receivedAt));
    }
}
