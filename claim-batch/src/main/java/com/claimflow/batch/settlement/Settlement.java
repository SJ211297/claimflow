package com.claimflow.batch.settlement;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimTransition;

/**
 * 지급 처리할 청구 1건.
 *
 * @param claim           PAID로 바뀐 청구
 * @param expectedVersion 바뀌기 전 버전. DB의 버전이 이 값과 같을 때만 저장한다.
 */
public record Settlement(Claim claim, long expectedVersion, ClaimTransition transition, long batchJobId) {
}
