package com.claimflow.claim.infrastructure.persistence;

import com.claimflow.claim.security.UserRole;

/** @param customerId 고객 계정일 때만 값이 있다 */
public record UserAccount(String username, String passwordHash, UserRole role, Long customerId) {

    @Override
    public String toString() {
        return "UserAccount[username=" + username + ", role=" + role + "]";
    }
}
