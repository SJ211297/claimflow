package com.claimflow.claim.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationRunner;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

/** 데이터를 모두 지우므로 다른 통합 테스트와 DB를 따로 쓴다. */
@ActiveProfiles("demo")
@TestPropertySource(properties = "demo.public-password=" + DemoDataIntegrationTest.PUBLIC_PASSWORD)
class DemoDataIntegrationTest extends IntegrationTestSupport {

    static final String PUBLIC_PASSWORD = "open-to-everyone";

    @Autowired
    @Qualifier("demoInitializer")
    ApplicationRunner demoInitializer;

    @Test
    void 켜면_여러_상태의_청구가_이력과_맞게_준비된다() throws Exception {
        assertThat(statusCounts()).containsExactly(
                "APPROVED 4", "DOC_REQUESTED 4", "PAID 6", "RECEIVED 5", "REJECTED 4", "UNDER_REVIEW 24");
        // 마지막 이력이 현재 상태와 같고, 이력 수가 버전과 맞는다
        assertThat(count("""
                SELECT COUNT(*) FROM claim c
                WHERE c.status <> (SELECT h.to_status FROM claim_status_history h
                                   WHERE h.id = (SELECT MAX(l.id) FROM claim_status_history l WHERE l.claim_id = c.id))
                   OR c.version + 1 <> (SELECT COUNT(*) FROM claim_status_history h WHERE h.claim_id = c.id)
                """)).isZero();
        assertThat(count("""
                SELECT COUNT(*) FROM claim c JOIN payment p ON p.claim_id = c.id AND p.amount = c.approved_amount
                WHERE c.status = 'PAID'
                """)).isEqualTo(6);
        getAs(REVIEWER, "/api/v1/review/claims?status=UNDER_REVIEW").andExpect(jsonPath("$.data.hasNext").value(true));
    }

    @Test
    void 안내한_계정으로만_로그인되고_관리자_계정은_열리지_않는다() throws Exception {
        mockMvc.perform(get("/api/v1/auth/demo-accounts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].username", contains(CUSTOMER, REVIEWER)))
                .andExpect(jsonPath("$.data[*].role", contains("CUSTOMER", "REVIEWER")))
                .andExpect(jsonPath("$.data[*].password", contains(PUBLIC_PASSWORD, PUBLIC_PASSWORD)));

        login(CUSTOMER, PUBLIC_PASSWORD).andExpect(status().isOk());
        login(REVIEWER, PUBLIC_PASSWORD).andExpect(status().isOk());
        for (String other : List.of(ADMIN, "reviewer2", OTHER_CUSTOMER)) {
            login(other, PUBLIC_PASSWORD).andExpect(status().isUnauthorized());
        }
        login(ADMIN, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void 방문자가_바꾼_내용은_초기화하면_사라지고_감사_로그는_남는다() throws Exception {
        List<String> before = statusCounts();
        String claimNo = createClaimUnderReview("500000");
        review(claimNo, "approve", "{\"approvedAmount\": 1000}").andExpect(status().isOk());
        assertThat(statusCounts()).isNotEqualTo(before);

        postAs(CUSTOMER, "/api/v1/agent-tokens", "{\"name\": \"내 비서\"}").andExpect(status().isCreated());

        demoInitializer.run(null);

        assertThat(statusCounts()).isEqualTo(before);
        getAs(REVIEWER, "/api/v1/review/claims/" + claimNo).andExpect(status().isNotFound());
        assertThat(count("SELECT COUNT(*) FROM outbox_event")).isZero();
        assertThat(count("SELECT COUNT(*) FROM idempotency_key")).isZero();
        assertThat(count("SELECT COUNT(*) FROM agent_token")).isZero();
        assertThat(count("SELECT COUNT(*) FROM audit_log WHERE action = 'APPROVE_CLAIM' AND target = '" + claimNo + "'"))
                .isEqualTo(1);
    }

    private ResultActions login(String username, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login").param("username", username).param("password", password));
    }

    private List<String> statusCounts() {
        return jdbcClient.sql("SELECT status || ' ' || COUNT(*) FROM claim GROUP BY status ORDER BY status")
                .query(String.class).list();
    }

    private int count(String sql) {
        return jdbcClient.sql(sql).query(Integer.class).single();
    }
}
