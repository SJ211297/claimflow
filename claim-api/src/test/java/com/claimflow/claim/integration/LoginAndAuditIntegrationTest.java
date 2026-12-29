package com.claimflow.claim.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.claimflow.claim.application.ClaimService;
import com.jayway.jsonpath.JsonPath;

class LoginAndAuditIntegrationTest extends IntegrationTestSupport {

    @Autowired
    ClaimService claimService;

    @Test
    void 환경변수로_받은_비밀번호로_로그인되고_DB에는_해시만_남는다() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").param("username", REVIEWER).param("password", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("REVIEWER"));

        assertThat(jdbcClient.sql("SELECT password_hash FROM user_account").query(String.class).list())
                .hasSize(5).allMatch(hash -> hash.startsWith("$2a$")).doesNotHaveDuplicates();
    }

    @Test
    void 남의_청구는_조회도_서류_제출도_없는_청구처럼_404다() throws Exception {
        String claimNo = createClaim("500000");

        getAs(OTHER_CUSTOMER, "/api/v1/claims/" + claimNo)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("CLAIM_NOT_FOUND"));
        postAs(OTHER_CUSTOMER, "/api/v1/claims/" + claimNo + "/documents", "{\"docType\": \"DIAGNOSIS\"}")
                .andExpect(status().isNotFound());

        assertThat(audits(claimNo)).containsExactly("customer2 VIEW_OWN_CLAIM FAILURE");
    }

    @Test
    void 고객이_다르면_같은_멱등성_키를_써도_서로_영향을_주지_않는다() throws Exception {
        String key = UUID.randomUUID().toString();
        String first = claimNoOf(requestCreate(key, POLICY_ID, "500000"));
        long otherPolicyId = jdbcClient.sql("SELECT id FROM policy WHERE product_code = 'HEALTH-PREMIUM-01'")
                .query(Long.class).single();

        String second = claimNoOf(mockMvc.perform(post("/api/v1/claims")
                .with(as(OTHER_CUSTOMER)).with(csrf())
                .header("Idempotency-Key", key).contentType("application/json")
                .content("{\"policyId\": %d, \"claimAmount\": 500000}".formatted(otherPolicyId)))
                .andExpect(status().isCreated()));

        assertThat(second).isNotEqualTo(first);
    }

    @Test
    void 조회와_승인과_실패한_시도가_로그인한_사람으로_기록된다() throws Exception {
        String claimNo = createClaimUnderReview("500000");
        getAs(REVIEWER, "/api/v1/review/claims/" + claimNo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.customer.rrn").value("900230-1******"));
        review(claimNo, "approve", "{\"approvedAmount\": 999999999}").andExpect(status().isUnprocessableEntity());
        review(claimNo, "approve", "{\"approvedAmount\": 1000}").andExpect(status().isOk());

        assertThat(audits(claimNo)).containsExactly(
                "reviewer1 START_REVIEW SUCCESS",
                "reviewer1 VIEW_CLAIM SUCCESS",
                "reviewer1 APPROVE_CLAIM FAILURE",
                "reviewer1 APPROVE_CLAIM SUCCESS");
        assertThat(jdbcClient.sql("""
                        SELECT h.actor FROM claim_status_history h JOIN claim c ON c.id = h.claim_id
                        WHERE c.claim_no = :claimNo AND h.to_status = 'APPROVED'
                        """).param("claimNo", claimNo).query(String.class).single()).isEqualTo("reviewer1");
    }

    @Test
    void 감사_로그를_저장하지_못하면_승인도_취소된다() throws Exception {
        String claimNo = createClaimUnderReview("500000");
        // actor 컬럼(50자)보다 긴 이름이라 감사 로그 저장만 실패한다. 이력에 남기는 이름은 정상이다.
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("a".repeat(51), null));
        try {
            assertThatThrownBy(() -> claimService.approve(claimNo, REVIEWER, BigDecimal.TEN))
                    .isInstanceOf(DataAccessException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }

        getAs(CUSTOMER, "/api/v1/claims/" + claimNo).andExpect(jsonPath("$.data.status").value("UNDER_REVIEW"));
        assertThat(historyCount(claimNo, "APPROVED")).isZero();
    }

    @Test
    void 관리자는_감사_로그를_최신순으로_빠짐없이_넘겨_볼_수_있다() throws Exception {
        String claimNo = createClaimUnderReview("500000");
        review(claimNo, "reject", "{\"reason\": \"보장 제외\"}");

        String first = getAs(ADMIN, "/api/v1/admin/audit-logs?size=1").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].action").value("REJECT_CLAIM"))
                .andExpect(jsonPath("$.data.items[0].channel").value("WEB"))
                .andReturn().getResponse().getContentAsString();
        Number next = JsonPath.read(first, "$.data.nextBeforeId");

        getAs(ADMIN, "/api/v1/admin/audit-logs?size=1&beforeId=" + next)
                .andExpect(jsonPath("$.data.items[0].action").value("START_REVIEW"))
                .andExpect(jsonPath("$.data.items[0].target").value(claimNo));
    }

    private List<String> audits(String claimNo) {
        return jdbcClient.sql("SELECT actor || ' ' || action || ' ' || result FROM audit_log WHERE target = :no ORDER BY id")
                .param("no", claimNo).query(String.class).list();
    }
}
