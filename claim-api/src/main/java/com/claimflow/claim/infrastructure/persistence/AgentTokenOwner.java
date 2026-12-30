package com.claimflow.claim.infrastructure.persistence;

/** 유효한 토큰의 주인. */
public record AgentTokenOwner(Long tokenId, String username, Long customerId) {
}
