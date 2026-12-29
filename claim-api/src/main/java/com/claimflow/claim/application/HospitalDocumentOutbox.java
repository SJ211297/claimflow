package com.claimflow.claim.application;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.DocumentType;
import com.claimflow.claim.infrastructure.persistence.OutboxEventMapper;
import com.claimflow.claim.outbox.HospitalDocumentRequested;
import com.claimflow.claim.outbox.OutboxEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 병원에 진단서를 요청할 일을 DB에 남긴다. 여기서 병원을 직접 호출하지 않는다.
 * 호출한 쪽의 트랜잭션에 함께 저장되므로, 청구와 요청 기록은 둘 다 남거나 둘 다 남지 않는다.
 */
@Component
public class HospitalDocumentOutbox {

    private final OutboxEventMapper outboxEventMapper;
    private final ObjectMapper objectMapper;

    public HospitalDocumentOutbox(OutboxEventMapper outboxEventMapper, ObjectMapper objectMapper) {
        this.outboxEventMapper = outboxEventMapper;
        this.objectMapper = objectMapper;
    }

    public void requestDiagnosis(Claim claim) {
        outboxEventMapper.insert(UUID.randomUUID().toString(), claim.getId(), OutboxEvent.HOSPITAL_DOCUMENT_REQUESTED,
                toJson(new HospitalDocumentRequested(claim.getClaimNo(), DocumentType.DIAGNOSIS)));
    }

    private String toJson(HospitalDocumentRequested payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("이벤트 내용을 JSON으로 바꾸지 못했습니다.", e);
        }
    }
}
