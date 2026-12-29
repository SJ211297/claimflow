package com.claimflow.batch.settlement;

import java.util.List;

import org.apache.ibatis.executor.BatchResult;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.batch.item.Chunk;
import org.springframework.batch.item.ItemWriter;
import org.springframework.stereotype.Component;

import com.claimflow.claim.domain.ClaimRepository;
import com.claimflow.claim.exception.OptimisticLockConflictException;
import com.claimflow.claim.infrastructure.persistence.ClaimStatusHistoryEntity;
import com.claimflow.claim.infrastructure.persistence.ClaimStatusHistoryMapper;

/**
 * 상태 변경, 지급 내역, 이력을 저장한다. Spring Batch가 묶음마다 여는 트랜잭션 안에서 실행되므로
 * 셋 중 하나라도 실패하면 그 묶음 전체가 롤백된다.
 */
@Component
public class SettlementWriter implements ItemWriter<Settlement> {

    private final ClaimRepository claimRepository;
    private final PaymentMapper paymentMapper;
    private final ClaimStatusHistoryMapper historyMapper;
    private final SqlSessionTemplate sqlSession;

    public SettlementWriter(ClaimRepository claimRepository, PaymentMapper paymentMapper,
                            ClaimStatusHistoryMapper historyMapper, SqlSessionTemplate sqlSession) {
        this.claimRepository = claimRepository;
        this.paymentMapper = paymentMapper;
        this.historyMapper = historyMapper;
        this.sqlSession = sqlSession;
    }

    @Override
    public void write(Chunk<? extends Settlement> chunk) {
        List<? extends Settlement> settlements = chunk.getItems();

        // 같은 SQL이 연달아 와야 한 번에 묶여 나간다. 한 건씩 세 SQL을 번갈아 부르면 묶이지 않는다.
        settlements.forEach(s -> claimRepository.updateStatus(s.claim(), s.expectedVersion()));
        verifyAllUpdated(settlements, sqlSession.flushStatements());

        settlements.forEach(s -> paymentMapper.insert(
                s.claim().getId(), s.claim().getApprovedAmount(), s.transition().changedAt(), s.batchJobId()));
        settlements.forEach(s -> historyMapper.insert(
                ClaimStatusHistoryEntity.of(s.claim().getId(), s.transition())));
        sqlSession.flushStatements();
    }

    /** 모아 보내면 updateStatus()의 반환값으로는 결과를 알 수 없다. 실제로 보낸 뒤 건별 변경 수를 확인한다. */
    private void verifyAllUpdated(List<? extends Settlement> settlements, List<BatchResult> results) {
        int index = 0;
        for (BatchResult result : results) {
            for (int updated : result.getUpdateCounts()) {
                if (updated != 1) {
                    throw new OptimisticLockConflictException(settlements.get(index).claim().getClaimNo());
                }
                index++;
            }
        }
        if (index != settlements.size()) {
            throw new IllegalStateException(
                    "상태를 변경한 건수가 다릅니다. 대상 %d건, 결과 %d건".formatted(settlements.size(), index));
        }
    }
}
