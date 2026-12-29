package com.claimflow.batch.outbox;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimRepository;
import com.claimflow.claim.infrastructure.persistence.ClaimDocumentMapper;
import com.claimflow.claim.infrastructure.persistence.OutboxEventMapper;
import com.claimflow.claim.outbox.HospitalDocumentRequested;
import com.claimflow.claim.outbox.OutboxEvent;
import com.claimflow.claim.outbox.OutboxFailureType;

/** 이벤트의 DB 처리만 맡는다. 메서드마다 짧은 트랜잭션이며, 이 안에서 병원을 호출하지 않는다. */
@Component
public class OutboxEventStore {

    private static final int MAX_ERROR_LENGTH = 500;

    private final OutboxEventMapper outboxEventMapper;
    private final ClaimRepository claimRepository;
    private final ClaimDocumentMapper claimDocumentMapper;
    private final OutboxProperties properties;

    public OutboxEventStore(OutboxEventMapper outboxEventMapper, ClaimRepository claimRepository,
                            ClaimDocumentMapper claimDocumentMapper, OutboxProperties properties) {
        this.outboxEventMapper = outboxEventMapper;
        this.claimRepository = claimRepository;
        this.claimDocumentMapper = claimDocumentMapper;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public List<OutboxEvent> findDue() {
        return outboxEventMapper.findDue(properties.batchSize());
    }

    /** 여러 워커가 같은 이벤트를 봐도 버전 조건 때문에 한 워커만 true를 받는다. */
    @Transactional
    public boolean acquire(OutboxEvent event) {
        return outboxEventMapper.acquire(event.id(), event.version(), properties.lease().toSeconds()) == 1;
    }

    /** 서류 저장과 이벤트 완료를 한 트랜잭션으로 묶어, 서류가 두 번 저장되거나 빠지지 않게 한다. */
    @Transactional
    public void complete(OutboxEvent event, HospitalDocumentRequested request) {
        requireLease(event, outboxEventMapper.markDone(event.id(), event.version()));
        Claim claim = claimRepository.findByClaimNo(request.claimNo())
                .orElseThrow(() -> new IllegalStateException("청구를 찾을 수 없습니다: " + request.claimNo()));
        claim.receiveHospitalDocument(request.docType()).ifPresent(claimDocumentMapper::insert);
    }

    /** @return 더 시도하지 않고 FAILED로 끝냈으면 true */
    @Transactional
    public boolean retryLater(OutboxEvent event, String error) {
        int failures = event.retryCount() + 1;
        if (failures >= properties.maxAttempts()) {
            markFailed(event, OutboxFailureType.EXHAUSTED, error);
            return true;
        }
        requireLease(event, outboxEventMapper.scheduleRetry(
                event.id(), event.version(), properties.delayAfter(failures).toSeconds(), truncate(error)));
        return false;
    }

    @Transactional
    public void reject(OutboxEvent event, String error) {
        markFailed(event, OutboxFailureType.REJECTED, error);
    }

    private void markFailed(OutboxEvent event, OutboxFailureType type, String error) {
        requireLease(event, outboxEventMapper.markFailed(event.id(), event.version(), type, truncate(error)));
    }

    private static void requireLease(OutboxEvent event, int updated) {
        if (updated == 0) {
            throw new LeaseLostException(event.id());
        }
    }

    private static String truncate(String error) {
        return error.length() <= MAX_ERROR_LENGTH ? error : error.substring(0, MAX_ERROR_LENGTH);
    }
}
