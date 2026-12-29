package com.claimflow.claim.integration;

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
import org.testcontainers.oracle.OracleContainer;

import com.jayway.jsonpath.JsonPath;

/**
 * 실제 Oracle에 Flyway 마이그레이션을 적용하고 HTTP 요청부터 DB까지 검증하는 테스트의 공통 기반.
 * 모든 하위 클래스가 같은 설정을 쓰므로 Spring 컨텍스트와 컨테이너는 한 번만 뜬다.
 * 테스트마다 청구를 새로 만들어 쓰므로 서로의 데이터에 영향을 주지 않는다.
 */
@Tag("integration")
@SpringBootTest
@AutoConfigureMockMvc
@Import(IntegrationTestSupport.OracleConfig.class)
abstract class IntegrationTestSupport {

    // V2 마이그레이션이 넣는 더미 계약. 보장 한도 5천만 원.
    static final long POLICY_ID = 1L;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcClient jdbcClient;

    // 키를 코드에 적지 않도록 실행할 때마다 새로 만든다. 로컬 .env의 키보다 우선한다.
    @DynamicPropertySource
    static void encryptionKey(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("pii.encryption-key", () -> Base64.getEncoder().encodeToString(key));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class OracleConfig {

        // @ServiceConnection이 접속 정보를 컨테이너 값으로 덮어쓴다.
        // 로컬 .env에 Oracle Cloud 주소가 있어도 테스트가 그 DB에 붙지 않는다.
        @Bean
        @ServiceConnection
        OracleContainer oracle() {
            return new OracleContainer("gvenzl/oracle-free:23.26.4-slim");
        }
    }

    ResultActions postJson(String path, String body) throws Exception {
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    ResultActions review(String claimNo, String action, String body) throws Exception {
        return postJson("/api/v1/review/claims/" + claimNo + "/" + action, body);
    }

    ResultActions requestCreate(long policyId, String claimAmount) throws Exception {
        return requestCreate(UUID.randomUUID().toString(), policyId, claimAmount);
    }

    ResultActions requestCreate(String idempotencyKey, long policyId, String claimAmount) throws Exception {
        return mockMvc.perform(post("/api/v1/claims")
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"policyId\": %d, \"claimAmount\": %s}".formatted(policyId, claimAmount)));
    }

    String createClaim(String claimAmount) throws Exception {
        return claimNoOf(requestCreate(POLICY_ID, claimAmount));
    }

    String createClaimUnderReview(String claimAmount) throws Exception {
        String claimNo = createClaim(claimAmount);
        review(claimNo, "start-review", "{\"actor\": \"REVIEWER-1\"}");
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
