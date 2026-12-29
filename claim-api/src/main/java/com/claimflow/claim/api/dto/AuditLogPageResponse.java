package com.claimflow.claim.api.dto;

import java.util.List;

import com.claimflow.common.audit.AuditLog;

/** @param nextBeforeId 다음 페이지를 조회할 때 beforeId로 보낼 값. 마지막 페이지면 null */
public record AuditLogPageResponse(List<AuditLog> items, Long nextBeforeId) {

    /** @param logs 다음 페이지가 있는지 알기 위해 size보다 1건 더 조회한 결과 */
    public static AuditLogPageResponse of(List<AuditLog> logs, int size) {
        List<AuditLog> items = logs.stream().limit(size).toList();
        return new AuditLogPageResponse(items, logs.size() > size ? items.get(size - 1).id() : null);
    }
}
