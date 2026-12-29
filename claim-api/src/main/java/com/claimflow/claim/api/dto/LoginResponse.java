package com.claimflow.claim.api.dto;

import com.claimflow.claim.security.LoginUser;

/** @param csrfToken 데이터를 바꾸는 요청(POST)의 X-CSRF-TOKEN 헤더에 넣어야 하는 값 */
public record LoginResponse(String username, String role, String csrfToken) {

    public static LoginResponse of(LoginUser user, String csrfToken) {
        return new LoginResponse(user.getUsername(), user.getRole().name(), csrfToken);
    }
}
