package com.claimflow.batch.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.claimflow.claim.outbox.HospitalDocumentRequested;
import com.claimflow.claim.outbox.OutboxEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 처리할 때가 된 이벤트를 꺼내 병원에 요청한다.
 * 맡기(트랜잭션) → 병원 호출(트랜잭션 없음) → 결과 저장(트랜잭션) 순서라, 병원이 느려도 DB 커넥션을 붙잡지 않는다.
 */
@Component
public class OutboxWorker {

    private static final Logger log = LoggerFactory.getLogger(OutboxWorker.class);

    private final OutboxEventStore store;
    private final HospitalClient hospitalClient;
    private final ObjectMapper objectMapper;

    public OutboxWorker(OutboxEventStore store, HospitalClient hospitalClient, ObjectMapper objectMapper) {
        this.store = store;
        this.hospitalClient = hospitalClient;
        this.objectMapper = objectMapper;
    }

    public void poll() {
        for (OutboxEvent event : store.findDue()) {
            try {
                // 호출 직전에 하나씩 맡는다. 한꺼번에 맡으면 뒤쪽 이벤트는 차례가 오기 전에 맡은 시간이 끝날 수 있다.
                if (store.acquire(event)) {
                    process(event.acquired());
                }
            } catch (LeaseLostException e) {
                log.warn("Outbox 이벤트 {}: {}", event.id(), e.getMessage());
            } catch (RuntimeException e) {
                // 결과를 저장하지 못해도 맡은 시간이 지나면 다시 처리된다. 나머지 이벤트는 계속 처리한다.
                log.error("Outbox 이벤트 {} 처리 결과를 저장하지 못했습니다.", event.id(), e);
            }
        }
    }

    private void process(OutboxEvent event) {
        try {
            HospitalDocumentRequested request = parse(event);
            hospitalClient.requestDocument(event.requestId(), request);
            store.complete(event, request);
            log.info("Outbox 이벤트 {} 완료: 청구 {}", event.id(), request.claimNo());
        } catch (LeaseLostException e) {
            throw e;
        } catch (HospitalRejectedException e) {
            store.reject(event, describe(e));
            log.error("Outbox 이벤트 {} 실패, 재시도하지 않음: {}", event.id(), describe(e));
        } catch (RuntimeException e) {
            boolean gaveUp = store.retryLater(event, describe(e));
            if (gaveUp) {
                log.error("Outbox 이벤트 {} 실패, {}번 모두 실패함: {}", event.id(), event.retryCount() + 1, describe(e));
            } else {
                log.warn("Outbox 이벤트 {} 실패, 나중에 재시도: {}", event.id(), describe(e));
            }
        }
    }

    private HospitalDocumentRequested parse(OutboxEvent event) {
        if (!OutboxEvent.HOSPITAL_DOCUMENT_REQUESTED.equals(event.eventType())) {
            throw new HospitalRejectedException("처리할 수 없는 이벤트 종류입니다: " + event.eventType(), null);
        }
        try {
            return objectMapper.readValue(event.payload(), HospitalDocumentRequested.class);
        } catch (JsonProcessingException e) {
            throw new HospitalRejectedException("이벤트 내용을 읽을 수 없습니다.", e);
        }
    }

    private static String describe(RuntimeException e) {
        return e.getClass().getSimpleName() + ": " + e.getMessage();
    }
}
