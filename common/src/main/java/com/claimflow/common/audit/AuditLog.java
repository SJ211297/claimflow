package com.claimflow.common.audit;

import java.time.LocalDateTime;

public record AuditLog(
        Long id,
        String actor,
        AuditChannel channel,
        String action,
        String target,
        AuditResult result,
        String maskedDetail,
        LocalDateTime createdAt
) {
}
