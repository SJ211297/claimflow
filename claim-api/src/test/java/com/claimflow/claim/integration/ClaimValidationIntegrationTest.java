package com.claimflow.claim.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ClaimValidationIntegrationTest extends IntegrationTestSupport {

    @Test
    void 청구_금액보다_많이_승인하면_422이고_상태가_바뀌지_않는다() throws Exception {
        String claimNo = createClaimUnderReview("500000");

        review(claimNo, "approve", "{\"actor\": \"REVIEWER-1\", \"approvedAmount\": 999999999}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("APPROVED_AMOUNT_EXCEEDED"));

        mockMvc.perform(get("/api/v1/claims/" + claimNo))
                .andExpect(jsonPath("$.data.status").value("UNDER_REVIEW"));
        assertThat(historyCount(claimNo, "APPROVED")).isZero();
    }

    @Test
    void 보장_한도를_넘는_청구도_접수되고_한도까지_승인된다() throws Exception {
        String claimNo = createClaimUnderReview("60000000");

        review(claimNo, "approve", "{\"actor\": \"REVIEWER-1\", \"approvedAmount\": 50000001}")
                .andExpect(status().isUnprocessableEntity());
        review(claimNo, "approve", "{\"actor\": \"REVIEWER-1\", \"approvedAmount\": 50000000}")
                .andExpect(status().isOk());
    }

    @Test
    void 해지된_계약으로는_접수할_수_없다() throws Exception {
        jdbcClient.sql("""
                INSERT INTO policy (id, customer_id, product_code, coverage_amount, status)
                SELECT 900001, MIN(id), 'TEST-TERMINATED', 1000000, 'TERMINATED' FROM customer
                """).update();

        requestCreate(900001L, "1000")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("POLICY_NOT_ACTIVE"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "100.999", "99999999999999999"})
    void 저장할_수_없는_금액은_400으로_거절한다(String amount) throws Exception {
        requestCreate(POLICY_ID, amount)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
    }

    @Test
    void 컬럼보다_긴_심사자_이름은_400으로_거절한다() throws Exception {
        String claimNo = createClaim("500000");

        review(claimNo, "start-review", "{\"actor\": \"" + "a".repeat(51) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
    }

    @Test
    void 한글_사유는_500자까지_저장된다() throws Exception {
        String claimNo = createClaim("500000");

        review(claimNo, "request-documents",
                "{\"actor\": \"REVIEWER-1\", \"reason\": \"" + "가".repeat(500) + "\"}")
                .andExpect(status().isOk());
    }

    @Test
    void 잘못된_JSON과_없는_경로도_공통_형식으로_응답한다() throws Exception {
        postJson("/api/v1/claims", "{bad")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.traceId").isNotEmpty());

        mockMvc.perform(get("/api/v1/no-such-path"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }
}
