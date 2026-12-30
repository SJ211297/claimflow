package com.claimflow.claim.security;

import java.io.IOException;
import java.util.Optional;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.claimflow.claim.infrastructure.persistence.AgentTokenOwner;

/** Authorization 헤더의 토큰으로 인증한다. 토큰이 있는 요청만 이 필터에 들어온다(SecurityConfig). */
class AgentTokenFilter extends OncePerRequestFilter {

    private static final String BEARER = "Bearer ";

    private final AgentTokenService tokenService;
    private final AgentCallLimiter limiter;
    private final SecurityResponseHandler handler;

    AgentTokenFilter(AgentTokenService tokenService, AgentCallLimiter limiter, SecurityResponseHandler handler) {
        this.tokenService = tokenService;
        this.limiter = limiter;
        this.handler = handler;
    }

    static boolean hasToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        return header != null && header.regionMatches(true, 0, BEARER, 0, BEARER.length());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = request.getHeader(HttpHeaders.AUTHORIZATION).substring(BEARER.length()).trim();
        Optional<AgentTokenOwner> owner = tokenService.authenticate(token);
        if (owner.isEmpty()) {
            handler.invalidAgentToken(response);
            return;
        }
        if (!limiter.tryCall(owner.get().tokenId())) {
            handler.tooManyAgentCalls(response);
            return;
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new AgentAuthentication(
                new LoginUser(owner.get().username(), "", UserRole.CUSTOMER, owner.get().customerId())));
        SecurityContextHolder.setContext(context);
        chain.doFilter(request, response);
    }
}
