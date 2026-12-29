package com.claimflow.claim.security;

public enum UserRole {
    /** 본인 청구를 접수하고 조회한다. */
    CUSTOMER,
    /** 청구를 심사한다. */
    REVIEWER,
    /** 감사 로그를 조회한다. 심사하는 사람과 감시하는 사람을 나누기 위해 심사 권한은 없다. */
    ADMIN
}
