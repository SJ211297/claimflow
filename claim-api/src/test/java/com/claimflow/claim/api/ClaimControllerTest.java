package com.claimflow.claim.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.claimflow.claim.application.ClaimService;
import com.claimflow.claim.application.IdempotencyService;
import com.claimflow.claim.exception.PolicyNotFoundException;
import com.claimflow.claim.infrastructure.persistence.IdempotencyKeyMapper;
import com.claimflow.claim.security.LoginUser;
import com.claimflow.claim.security.UserRole;
import com.fasterxml.jackson.databind.ObjectMapper;

class ClaimControllerTest {

    private final ClaimService claimService = mock(ClaimService.class);
    private final IdempotencyService idempotencyService =
            new IdempotencyService(mock(IdempotencyKeyMapper.class), new ObjectMapper());
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ClaimController(claimService, idempotencyService))
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @BeforeEach
    void login() {
        LoginUser user = new LoginUser("customer1", "", UserRole.CUSTOMER, 10L);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 없는_계약으로_접수하면_404와_공통_응답_형식을_돌려준다() throws Exception {
        when(claimService.createClaim(any(), eq(999L), any())).thenThrow(new PolicyNotFoundException(999L));

        mockMvc.perform(post("/api/v1/claims")
                        .header("Idempotency-Key", "test-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"policyId\": 999, \"claimAmount\": 500000}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("POLICY_NOT_FOUND"));
    }

    @Test
    void 예상하지_못한_오류는_내부_정보를_숨기고_500으로_응답한다() throws Exception {
        when(claimService.createClaim(any(), any(), any())).thenThrow(new IllegalStateException("ORA-00942 내부 정보"));

        mockMvc.perform(post("/api/v1/claims")
                        .header("Idempotency-Key", "test-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"policyId\": 1, \"claimAmount\": 500000}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.error.message").value("일시적인 오류가 발생했습니다."));
    }
}
