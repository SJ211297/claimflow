package com.claimflow.claim.security;

import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;

/** 로그인한 사용자. 세션에 보관되며, 비밀번호 해시는 로그인 직후 Spring Security가 지운다. */
public class LoginUser extends User {

    private static final long serialVersionUID = 1L;

    private final UserRole role;
    private final Long customerId;

    public LoginUser(String username, String passwordHash, UserRole role, Long customerId) {
        super(username, passwordHash, AuthorityUtils.createAuthorityList("ROLE_" + role.name()));
        this.role = role;
        this.customerId = customerId;
    }

    public UserRole getRole() {
        return role;
    }

    /** 고객 계정일 때만 값이 있다. */
    public Long getCustomerId() {
        return customerId;
    }
}
