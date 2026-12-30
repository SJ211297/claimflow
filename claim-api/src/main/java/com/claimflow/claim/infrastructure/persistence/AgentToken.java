package com.claimflow.claim.infrastructure.persistence;

import java.time.LocalDateTime;

/** 고객에게 보여 줄 토큰 정보. 원본 토큰은 어디에도 없다. */
public record AgentToken(Long id, String name, LocalDateTime createdAt, LocalDateTime expiresAt,
                         LocalDateTime lastUsedAt) {
}
