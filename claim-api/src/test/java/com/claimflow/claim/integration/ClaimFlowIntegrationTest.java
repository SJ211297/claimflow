package com.claimflow.claim.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

class ClaimFlowIntegrationTest extends IntegrationTestSupport {

    @Test
    void 접수부터_승인까지_상태와_이력이_DB에_저장된다() throws Exception {
        String claimNo = createClaim("500000");
        review(claimNo, "request-documents", "{\"actor\": \"REVIEWER-1\", \"reason\": \"진단서 누락\"}")
                .andExpect(status().isOk());
        review(claimNo, "start-review", "{\"actor\": \"REVIEWER-1\"}").andExpect(status().isOk());
        review(claimNo, "approve", "{\"actor\": \"REVIEWER-1\", \"approvedAmount\": 450000}")
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/claims/" + claimNo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.approvedAmount").value(450000));

        List<String> history = jdbcClient.sql("""
                        SELECT h.to_status
                        FROM claim_status_history h JOIN claim c ON c.id = h.claim_id
                        WHERE c.claim_no = :claimNo ORDER BY h.id
                        """)
                .param("claimNo", claimNo).query(String.class).list();
        assertThat(history).containsExactly("RECEIVED", "DOC_REQUESTED", "UNDER_REVIEW", "APPROVED");
    }

    @Test
    void 승인된_청구를_부지급하면_409이고_이력이_남지_않는다() throws Exception {
        String claimNo = createClaimUnderReview("500000");
        review(claimNo, "approve", "{\"actor\": \"REVIEWER-1\", \"approvedAmount\": 450000}");

        review(claimNo, "reject", "{\"actor\": \"REVIEWER-2\", \"reason\": \"번복\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATUS_TRANSITION"));

        assertThat(historyCount(claimNo, "REJECTED")).isZero();
    }

    // 타이밍에 따라 버전 충돌 또는 상태 전이 오류로 막힌다. 어느 쪽이든 한 명만 성공해야 한다.
    @RepeatedTest(5)
    void 두_심사자가_동시에_승인하면_한_명만_성공한다() throws Exception {
        String claimNo = createClaimUnderReview("500000");
        CyclicBarrier barrier = new CyclicBarrier(2);
        Callable<Integer> approve = () -> {
            barrier.await();
            return review(claimNo, "approve", "{\"actor\": \"REVIEWER\", \"approvedAmount\": 1000}")
                    .andReturn().getResponse().getStatus();
        };

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Integer> first = executor.submit(approve);
            Future<Integer> second = executor.submit(approve);
            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(200, 409);
        }
        assertThat(historyCount(claimNo, "APPROVED")).isEqualTo(1);
    }
}
