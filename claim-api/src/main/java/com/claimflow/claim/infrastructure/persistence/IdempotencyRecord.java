package com.claimflow.claim.infrastructure.persistence;

public record IdempotencyRecord(String requestHash, String responseBody) {
}
