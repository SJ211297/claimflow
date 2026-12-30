package com.claimflow.claim.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.claimflow.claim.application.ClaimService;
import com.claimflow.claim.application.IdempotencyService;
import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.infrastructure.persistence.UserAccount;
import com.claimflow.claim.infrastructure.persistence.UserAccountMapper;
import com.claimflow.claim.security.LoginAttemptLimiter;
import com.claimflow.claim.security.LoginUser;
import com.claimflow.claim.security.LoginUserService;
import com.claimflow.claim.security.SecurityConfig;
import com.claimflow.claim.security.SecurityResponseHandler;
import com.claimflow.claim.security.UserRole;
import com.claimflow.common.audit.AuditResult;
import com.claimflow.common.audit.AuditTrail;
import com.claimflow.common.audit.persistence.AuditLogMapper;
import com.jayway.jsonpath.JsonPath;

/** 로그인과 권한 규칙을 DB 없이 확인한다. */
@WebMvcTest
@Import({SecurityConfig.class, SecurityResponseHandler.class, LoginUserService.class, LoginAttemptLimiter.class})
class SecurityRulesTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    PasswordEncoder passwordEncoder;

    @MockitoBean
    ClaimService claimService;
    @MockitoBean
    IdempotencyService idempotencyService;
    @MockitoBean
    UserAccountMapper userAccountMapper;
    @MockitoBean
    AuditLogMapper auditLogMapper;
    @MockitoBean
    AuditTrail auditTrail;

    @BeforeEach
    void accounts() {
        when(userAccountMapper.findByUsername("reviewer1")).thenReturn(Optional.of(
                new UserAccount("reviewer1", passwordEncoder.encode("correct"), UserRole.REVIEWER, null)));
        when(userAccountMapper.findByUsername("no-password")).thenReturn(Optional.of(
                new UserAccount("no-password", null, UserRole.REVIEWER, null)));
    }

    @ParameterizedTest
    @CsvSource({
            "/api/v1/review/claims,     CUSTOMER, 403",
            "/api/v1/review/claims,     REVIEWER, 200",
            "/api/v1/review/claims,     ADMIN,    403",
            "/api/v1/admin/audit-logs,  CUSTOMER, 403",
            "/api/v1/admin/audit-logs,  REVIEWER, 403",
            "/api/v1/admin/audit-logs,  ADMIN,    200",
            "/api/v1/claims/CL-1,       REVIEWER, 403",
            "/api/v1/claims/CL-1,       ADMIN,    403",
            "/api/v1/claims,            CUSTOMER, 200",
            "/api/v1/claims,            REVIEWER, 403",
            "/api/v1/policies,          CUSTOMER, 200",
            "/api/v1/policies,          REVIEWER, 403",
    })
    void 역할에_맞는_API만_쓸_수_있다(String path, UserRole role, int expected) throws Exception {
        mockMvc.perform(get(path).with(user(loginUser(role)))).andExpect(status().is(expected));
    }

    @Test
    void 로그인하지_않으면_401이고_세션을_만들지_않는다() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/v1/review/claims"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));

        assertThat(result.andReturn().getRequest().getSession(false)).isNull();
    }

    @Test
    void CSRF_토큰이_없으면_로그인했어도_승인할_수_없다() throws Exception {
        mockMvc.perform(post("/api/v1/review/claims/CL-1/approve").with(user(loginUser(UserRole.REVIEWER)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approvedAmount\": 1000}"))
                .andExpect(status().isForbidden());

        verify(claimService, never()).approve(any(), any(), any());
    }

    @Test
    void 요청에_다른_심사자_이름을_적어도_로그인한_사람으로_처리한다() throws Exception {
        when(claimService.reject(any(), any(), any())).thenReturn(Claim.receive("CL-1", 1L, BigDecimal.TEN));

        mockMvc.perform(post("/api/v1/review/claims/CL-1/reject").with(user(loginUser(UserRole.REVIEWER))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actor\": \"reviewer2\", \"reason\": \"보장 제외\"}"))
                .andExpect(status().isOk());

        verify(claimService).reject("CL-1", "tester", "보장 제외");
    }

    @Test
    void 로그인하면_받은_세션과_토큰으로_요청하고_로그아웃하면_다시_막힌다() throws Exception {
        ResultActions login = login("reviewer1", "correct")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("reviewer1"))
                .andExpect(jsonPath("$.data.role").value("REVIEWER"));
        MockHttpSession session = (MockHttpSession) login.andReturn().getRequest().getSession(false);
        String token = JsonPath.read(login.andReturn().getResponse().getContentAsString(), "$.data.csrfToken");
        verify(auditTrail).record("reviewer1", "LOGIN", "reviewer1", AuditResult.SUCCESS, null);

        mockMvc.perform(get("/api/v1/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("reviewer1"))
                .andExpect(jsonPath("$.data.csrfToken").isNotEmpty());

        mockMvc.perform(post("/api/v1/auth/logout").session(session).header("X-CSRF-TOKEN", token))
                .andExpect(status().isOk());
        assertThat(session.isInvalid()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
            "reviewer1,   wrong,   reviewer1",
            "no-password, correct, no-password",
            "my-secret,   correct, (없는 계정)",
    })
    void 로그인에_실패하면_이유를_구분하지_않고_시도를_기록한다(String username, String password, String target)
            throws Exception {
        login(username, password)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("LOGIN_FAILED"))
                .andExpect(jsonPath("$.error.message").value("아이디 또는 비밀번호가 올바르지 않습니다."));

        verify(auditTrail).record(eq("anonymous"), eq("LOGIN"), eq(target), eq(AuditResult.FAILURE), any());
        verify(auditTrail, never()).record(any(), any(), any(), eq(AuditResult.SUCCESS), isNull());
    }

    @Test
    void 다섯_번_실패하면_맞는_비밀번호도_막고_다른_곳의_로그인은_막지_않는다() throws Exception {
        for (int i = 0; i < 5; i++) {
            // 아이디 앞에 공백을 붙여도 같은 시도로 센다
            login("203.0.113.1", " ".repeat(i) + "reviewer1", "wrong").andExpect(status().isUnauthorized());
        }

        for (int i = 0; i < 3; i++) {
            login("203.0.113.1", "reviewer1", "correct")
                    .andExpect(status().isTooManyRequests())
                    .andExpect(header().string("Retry-After", "600"))
                    .andExpect(jsonPath("$.error.code").value("TOO_MANY_LOGIN_ATTEMPTS"));
        }

        verify(auditTrail, times(1)).record("anonymous", "LOGIN", "reviewer1", AuditResult.FAILURE, "TooManyAttempts");
        login("203.0.113.2", "reviewer1", "correct").andExpect(status().isOk());
    }

    @Test
    void 공개용_서버가_아니면_체험_계정을_알려_주지_않는다() throws Exception {
        mockMvc.perform(get("/api/v1/auth/demo-accounts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void 로그인에_성공하면_실패_횟수를_다시_센다() throws Exception {
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 4; i++) {
                login("203.0.113.3", "reviewer1", "wrong").andExpect(status().isUnauthorized());
            }
            login("203.0.113.3", "reviewer1", "correct").andExpect(status().isOk());
        }
    }

    private ResultActions login(String ip, String username, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login").param("username", username).param("password", password)
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                }));
    }

    private ResultActions login(String username, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login").param("username", username).param("password", password));
    }

    private static LoginUser loginUser(UserRole role) {
        return new LoginUser("tester", "", role, role == UserRole.CUSTOMER ? 10L : null);
    }
}
