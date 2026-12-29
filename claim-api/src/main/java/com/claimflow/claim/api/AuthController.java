package com.claimflow.claim.api;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.claimflow.claim.api.dto.LoginResponse;
import com.claimflow.claim.demo.DemoAccount;
import com.claimflow.claim.security.LoginUser;
import com.claimflow.common.response.ApiResponse;

/** 로그인과 로그아웃은 Spring Security 필터가 처리한다(SecurityConfig). */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final ObjectProvider<DemoAccount> demoAccount;

    public AuthController(ObjectProvider<DemoAccount> demoAccount) {
        this.demoAccount = demoAccount;
    }

    /** 로그인 화면에 보여 줄 체험 계정. demo 프로필이 아니면 null이다. */
    @GetMapping("/demo-account")
    public ApiResponse<DemoAccount> demoAccount() {
        return ApiResponse.success(demoAccount.getIfAvailable());
    }

    /** 화면을 새로고침했을 때 로그인 상태와 CSRF 토큰을 다시 받는다. */
    @GetMapping("/me")
    public ApiResponse<LoginResponse> me(@AuthenticationPrincipal LoginUser user, CsrfToken csrfToken) {
        return ApiResponse.success(LoginResponse.of(user, csrfToken.getToken()));
    }
}
