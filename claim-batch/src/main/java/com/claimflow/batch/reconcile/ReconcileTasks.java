package com.claimflow.batch.reconcile;

import java.time.LocalDateTime;
import java.util.List;

import org.mybatis.spring.SqlSessionTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.StepContribution;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.stereotype.Component;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimRepository;
import com.claimflow.claim.domain.ClaimStatus;
import com.claimflow.claim.infrastructure.persistence.OutboxEventMapper;
import com.claimflow.claim.outbox.HospitalDocumentOutbox;

/**
 * 워커가 스스로 풀지 못하는 건을 찾아 맞춘다. 병원을 직접 부르지 않고, 워커가 처리하도록 이벤트만 고친다.
 * 메서드 하나가 Step 하나이며, 호출될 때마다 Spring Batch가 트랜잭션을 새로 연다.
 */
@Component
public class ReconcileTasks {

    private static final Logger log = LoggerFactory.getLogger(ReconcileTasks.class);
    private static final int MAX_REPORTED = 20;

    private final OutboxEventMapper outboxEventMapper;
    private final ClaimRepository claimRepository;
    private final HospitalDocumentOutbox hospitalDocumentOutbox;
    private final SqlSessionTemplate sqlSession;
    private final ReconcileProperties properties;

    public ReconcileTasks(OutboxEventMapper outboxEventMapper, ClaimRepository claimRepository,
                          HospitalDocumentOutbox hospitalDocumentOutbox, SqlSessionTemplate sqlSession,
                          ReconcileProperties properties) {
        this.outboxEventMapper = outboxEventMapper;
        this.claimRepository = claimRepository;
        this.hospitalDocumentOutbox = hospitalDocumentOutbox;
        this.sqlSession = sqlSession;
        this.properties = properties;
    }

    /** 병원 장애가 길어져 포기한 요청을 되살린다. */
    RepeatStatus reviveExhausted(StepContribution contribution, ChunkContext context) {
        outboxEventMapper.reviveExhausted(ClaimStatus.beforeDecision(), properties.maxRevivals());
        // 배치 앱은 SQL을 모아 보내므로, 실제로 보낸 뒤에야 몇 건이 바뀌었는지 알 수 있다.
        int revived = sqlSession.flushStatements().get(0).getUpdateCounts()[0];
        contribution.incrementWriteCount(revived);
        log.info("되살린 요청: {}건", revived);
        return RepeatStatus.FINISHED;
    }

    /** 요청 기록이 없는 청구에 요청을 만든다. 만든 청구는 조회 대상에서 빠지므로, 남지 않을 때까지 같은 조회를 반복한다. */
    RepeatStatus createMissing(StepContribution contribution, ChunkContext context) {
        List<Claim> claims = claimRepository.findWithoutHospitalRequest(
                LocalDateTime.now().minus(properties.missingAfter()), properties.batchSize());
        claims.forEach(hospitalDocumentOutbox::requestDiagnosis);
        contribution.incrementWriteCount(claims.size());
        log.info("새로 만든 요청: {}건", claims.size());
        return RepeatStatus.continueIf(claims.size() == properties.batchSize());
    }

    /** 자동으로 풀 수 없는 건을 로그와 배치 실행 기록에 남긴다. */
    RepeatStatus reportUnresolved(StepContribution contribution, ChunkContext context) {
        List<String> claimNos = outboxEventMapper.findClaimNosNeedingAttention(
                ClaimStatus.beforeDecision(), properties.maxRevivals(), MAX_REPORTED);
        int overdue = outboxEventMapper.countOverdue(properties.overdueAfter().toSeconds());
        if (!claimNos.isEmpty()) {
            log.warn("확인이 필요한 병원 요청(최대 {}건 표시): {}", MAX_REPORTED, claimNos);
        }
        if (overdue > 0) {
            log.warn("처리가 밀린 요청이 {}건 있습니다. 워커가 실행 중인지 확인하세요.", overdue);
        }
        contribution.setExitStatus(ExitStatus.COMPLETED.addExitDescription(
                "확인 필요 %s, 밀린 요청 %d건".formatted(claimNos, overdue)));
        return RepeatStatus.FINISHED;
    }
}
