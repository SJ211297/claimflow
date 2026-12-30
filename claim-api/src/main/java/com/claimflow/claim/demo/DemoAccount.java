package com.claimflow.claim.demo;

import com.claimflow.claim.security.UserRole;

/** 로그인 화면에 공개하는 체험 계정. */
public record DemoAccount(UserRole role, String username, String password) {
}
