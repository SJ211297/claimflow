package com.claimflow.batch.settlement;

import java.util.ArrayDeque;
import java.util.Queue;

import org.springframework.batch.item.ItemReader;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimRepository;
import com.claimflow.claim.domain.ClaimStatus;

/**
 * 승인된 청구를 키셋 방식으로 한 묶음씩 읽는다. 메모리에는 한 묶음만 올라간다.
 *
 * OFFSET을 쓰면 느릴 뿐 아니라 결과도 틀린다. 처리한 청구는 PAID가 되어 목록에서 빠지므로,
 * 다음 페이지로 건너뛸 때 아직 처리하지 않은 청구까지 건너뛰게 된다.
 *
 * 마지막 위치를 따로 저장하지 않는다. 재시작하면 처음부터 읽지만, 이미 지급한 청구는 APPROVED가 아니라서
 * 자연히 실패한 묶음부터 이어진다. 실패한 사이 새로 승인된 앞 번호 청구도 놓치지 않는다.
 */
public class ApprovedClaimReader implements ItemReader<Claim> {

    private final ClaimRepository claimRepository;
    private final int pageSize;
    private final Queue<Claim> buffer = new ArrayDeque<>();
    private long lastId = 0;

    public ApprovedClaimReader(ClaimRepository claimRepository, int pageSize) {
        this.claimRepository = claimRepository;
        this.pageSize = pageSize;
    }

    @Override
    public Claim read() {
        if (buffer.isEmpty()) {
            buffer.addAll(claimRepository.findByStatusAfterId(ClaimStatus.APPROVED, lastId, pageSize));
        }
        Claim claim = buffer.poll();
        if (claim != null) {
            lastId = claim.getId();
        }
        return claim; // null이면 Spring Batch가 더 읽을 것이 없다고 판단한다.
    }
}
