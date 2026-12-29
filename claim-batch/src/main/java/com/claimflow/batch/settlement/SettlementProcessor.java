package com.claimflow.batch.settlement;

import org.springframework.batch.item.ItemProcessor;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimTransition;

/** 상태는 SQL로 직접 바꾸지 않고 도메인 규칙(Claim.markAsPaid)을 거친다. */
public class SettlementProcessor implements ItemProcessor<Claim, Settlement> {

    private static final String ACTOR = "BATCH";

    private final long batchJobId;

    public SettlementProcessor(long batchJobId) {
        this.batchJobId = batchJobId;
    }

    @Override
    public Settlement process(Claim claim) {
        long expectedVersion = claim.getVersion();
        ClaimTransition transition = claim.markAsPaid(ACTOR, "지급 정산 배치 #" + batchJobId);
        return new Settlement(claim, expectedVersion, transition, batchJobId);
    }
}
