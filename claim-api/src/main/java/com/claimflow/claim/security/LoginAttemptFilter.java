package com.claimflow.claim.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/** 로그인 필터보다 먼저 실행된다. 막힌 요청은 DB 조회와 느린 비밀번호 해시 계산을 하지 않는다. */
class LoginAttemptFilter extends OncePerRequestFilter {

    private final RequestMatcher loginRequest;
    private final LoginAttemptLimiter limiter;
    private final SecurityResponseHandler handler;

    LoginAttemptFilter(RequestMatcher loginRequest, LoginAttemptLimiter limiter, SecurityResponseHandler handler) {
        this.loginRequest = loginRequest;
        this.limiter = limiter;
        this.handler = handler;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (loginRequest.matches(request)) {
            LoginAttemptLimiter.Result result =
                    limiter.tryAttempt(request.getRemoteAddr(), request.getParameter("username"));
            if (result != LoginAttemptLimiter.Result.ALLOWED) {
                handler.loginBlocked(request, response, result == LoginAttemptLimiter.Result.JUST_BLOCKED);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
