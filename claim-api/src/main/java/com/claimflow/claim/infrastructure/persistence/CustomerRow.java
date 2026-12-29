package com.claimflow.claim.infrastructure.persistence;

/** customer 테이블에 저장된 그대로의 값. 주민번호는 암호문이다. */
public record CustomerRow(Long id, String name, String rrnEncrypted, String phone) {
}
