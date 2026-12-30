package com.claimflow.claim.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Component;

import com.claimflow.claim.api.dto.LoginResponse;
import com.claimflow.claim.infrastructure.persistence.UserAccountMapper;
import com.claimflow.common.audit.AuditResult;
import com.claimflow.common.audit.AuditTrail;
import com.claimflow.common.response.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;

/** 컨트롤러에 닿기 전에 Spring Security가 끝내는 요청도 공통 응답 형식으로 답하고, 로그인 시도를 기록한다. */
@Component
public class SecurityResponseHandler {

    private static final String LOGIN = "LOGIN";

    private final ObjectMapper objectMapper;
    private final AuditTrail auditTrail;
    private final UserAccountMapper userAccountMapper;
    private final LoginAttemptLimiter limiter;

    public SecurityResponseHandler(ObjectMapper objectMapper, AuditTrail auditTrail,
                                   UserAccountMapper userAccountMapper, LoginAttemptLimiter limiter) {
        this.objectMapper = objectMapper;
        this.auditTrail = auditTrail;
        this.userAccountMapper = userAccountMapper;
        this.limiter = limiter;
    }

    void loginSucceeded(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {
        LoginUser user = (LoginUser) authentication.getPrincipal();
        limiter.reset(request.getRemoteAddr(), user.getUsername());
        auditTrail.record(user.getUsername(), LOGIN, user.getUsername(), AuditResult.SUCCESS, null);
        CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        write(response, HttpStatus.OK, ApiResponse.success(LoginResponse.of(user, csrfToken.getToken())));
    }

    void loginFailed(HttpServletRequest request, HttpServletResponse response, AuthenticationException e)
            throws IOException {
        recordLoginFailure(request, e.getClass().getSimpleName());
        // 아이디가 있는지 알 수 없도록 이유를 구분하지 않는다.
        write(response, HttpStatus.UNAUTHORIZED,
                ApiResponse.error("LOGIN_FAILED", "아이디 또는 비밀번호가 올바르지 않습니다."));
    }

    /** @param first 막히기 시작한 첫 요청. 이후 요청까지 기록하면 공격자가 감사 로그를 채울 수 있다. */
    void loginBlocked(HttpServletRequest request, HttpServletResponse response, boolean first) throws IOException {
        if (first) {
            recordLoginFailure(request, "TooManyAttempts");
        }
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(limiter.window().toSeconds()));
        write(response, HttpStatus.TOO_MANY_REQUESTS, ApiResponse.error("TOO_MANY_LOGIN_ATTEMPTS",
                "로그인 시도가 너무 많습니다. %d분 뒤에 다시 시도해 주세요.".formatted(limiter.window().toMinutes())));
    }

    private void recordLoginFailure(HttpServletRequest request, String reason) {
        String username = request.getParameter("username");
        // 아이디 칸에 비밀번호를 잘못 넣는 일이 흔하므로, 실제로 있는 계정일 때만 입력값을 남긴다.
        boolean known = username != null && userAccountMapper.findByUsername(username).isPresent();
        auditTrail.record("anonymous", LOGIN, known ? username : "(없는 계정)", AuditResult.FAILURE, reason);
    }

    void loggedOut(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {
        write(response, HttpStatus.OK, ApiResponse.success(null));
    }

    void unauthenticated(HttpServletRequest request, HttpServletResponse response, AuthenticationException e)
            throws IOException {
        write(response, HttpStatus.UNAUTHORIZED, ApiResponse.error("UNAUTHENTICATED", "로그인이 필요합니다."));
    }

    void accessDenied(HttpServletRequest request, HttpServletResponse response, AccessDeniedException e)
            throws IOException {
        write(response, HttpStatus.FORBIDDEN,
                ApiResponse.error("FORBIDDEN", "권한이 없거나 CSRF 토큰이 올바르지 않습니다."));
    }

    void invalidAgentToken(HttpServletResponse response) throws IOException {
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        write(response, HttpStatus.UNAUTHORIZED,
                ApiResponse.error("INVALID_AGENT_TOKEN", "토큰이 올바르지 않거나, 만료 또는 폐기되었습니다."));
    }

    void tooManyAgentCalls(HttpServletResponse response) throws IOException {
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(AgentCallLimiter.WINDOW.toSeconds()));
        write(response, HttpStatus.TOO_MANY_REQUESTS,
                ApiResponse.error("TOO_MANY_AGENT_CALLS", "호출이 너무 많습니다. 1분 뒤에 다시 시도해 주세요."));
    }

    /** AI가 허용되지 않은 일을 시도한 것이므로 감사 로그에 남긴다. 기록되는 양은 호출 횟수 제한으로 막힌다. */
    void agentDenied(HttpServletRequest request, HttpServletResponse response, AccessDeniedException e)
            throws IOException {
        String target = request.getMethod() + " " + request.getRequestURI();
        auditTrail.record(request.getRemoteUser(), "AGENT_DENIED",
                target.length() <= 100 ? target : target.substring(0, 100), AuditResult.FAILURE, null);
        write(response, HttpStatus.FORBIDDEN,
                ApiResponse.error("AGENT_READ_ONLY", "이 토큰으로는 내 청구 조회만 할 수 있습니다."));
    }

    private void write(HttpServletResponse response, HttpStatus status, ApiResponse<?> body) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), body);
    }
}
