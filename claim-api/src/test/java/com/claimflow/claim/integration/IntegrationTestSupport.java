package com.claimflow.claim.integration;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.oracle.OracleContainer;

import com.claimflow.claim.security.LoginUserService;
import com.jayway.jsonpath.JsonPath;

/**
 * 실제 Oracle에 Flyway 마이그레이션을 적용하고 HTTP 요청부터 DB까지 검증하는 테스트의 공통 기반.
 * 하위 클래스가 같은 설정을 쓰므로 Spring 컨텍스트와 컨테이너는 한 번만 뜬다. 데이터를 모두 지우는 DemoDataIntegrationTest만 따로 띄운다.
 * 테스트마다 청구를 새로 만들어 쓰므로 서로의 데이터에 영향을 주지 않는다.
 */
@Tag("integration")
@SpringBootTest
@AutoConfigureMockMvc
@Import(IntegrationTestSupport.OracleConfig.class)
abstract class IntegrationTestSupport {

    // 마이그레이션이 넣는 더미 계약과 계정. 1번 계약은 customer1의 것이고 보장 한도는 5천만 원이다.
    static final long POLICY_ID = 1L;
    static final String CUSTOMER = "customer1";
    static final String OTHER_CUSTOMER = "customer2";
    static final String REVIEWER = "reviewer1";
    static final String ADMIN = "admin1";
    static final String PASSWORD = UUID.randomUUID().toString();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    LoginUserService loginUserService;

    // 키를 코드에 적지 않도록 실행할 때마다 새로 만든다. 로컬 .env의 키보다 우선한다.
    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("pii.encryption-key", () -> Base64.getEncoder().encodeToString(key));
        registry.add("demo.user-password", () -> PASSWORD);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class OracleConfig {

        // @ServiceConnection이 접속 정보를 컨테이너 값으로 덮어쓴다.
        // 로컬 .env에 Oracle Cloud 주소가 있어도 테스트가 그 DB에 붙지 않는다.
        @Bean
        @ServiceConnection
        OracleContainer oracle() {
            // demo 프로필은 이 계정에서만 데이터를 지운다(DemoDataIntegrationTest).
            return new OracleContainer("gvenzl/oracle-free:23.26.4-slim").withUsername("claimflow_demo");
        }
    }

    /** 로그인한 상태로 만든다. 실제 로그인 과정은 LoginIntegrationTest에서 따로 확인한다. */
    RequestPostProcessor as(String username) {
        return user(loginUserService.loadUserByUsername(username));
    }

    ResultActions getAs(String username, String path) throws Exception {
        return mockMvc.perform(get(path).with(as(username)));
    }

    ResultActions postAs(String username, String path, String body) throws Exception {
        return mockMvc.perform(post(path).with(as(username)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    ResultActions review(String claimNo, String action, String body) throws Exception {
        return postAs(REVIEWER, "/api/v1/review/claims/" + claimNo + "/" + action, body);
    }

    ResultActions requestCreate(long policyId, String claimAmount) throws Exception {
        return requestCreate(UUID.randomUUID().toString(), policyId, claimAmount);
    }

    ResultActions requestCreate(String idempotencyKey, long policyId, String claimAmount) throws Exception {
        return mockMvc.perform(post("/api/v1/claims")
                .with(as(CUSTOMER)).with(csrf())
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"policyId\": %d, \"claimAmount\": %s}".formatted(policyId, claimAmount)));
    }

    String createClaim(String claimAmount) throws Exception {
        return claimNoOf(requestCreate(POLICY_ID, claimAmount));
    }

    String createClaimUnderReview(String claimAmount) throws Exception {
        String claimNo = createClaim(claimAmount);
        review(claimNo, "start-review", "{}");
        return claimNo;
    }

    static String claimNoOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.claimNo");
    }

    int historyCount(String claimNo, String toStatus) {
        return jdbcClient.sql("""
                        SELECT COUNT(*)
                        FROM claim_status_history h JOIN claim c ON c.id = h.claim_id
                        WHERE c.claim_no = :claimNo AND h.to_status = :toStatus
                        """)
                .param("claimNo", claimNo)
                .param("toStatus", toStatus)
                .query(Integer.class)
                .single();
    }
}
