package com.claimflow.claim.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.JsonPath;

class IdempotencyIntegrationTest extends IntegrationTestSupport {

    private final String key = UUID.randomUUID().toString();

    @Test
    void 같은_키로_두_번_접수하면_청구는_한_건이고_처음_결과를_돌려준다() throws Exception {
        int before = claimCount();
        String first = requestCreate(key, POLICY_ID, "500000").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        // 금액 표기만 다른 같은 요청
        String second = requestCreate(key, POLICY_ID, "500000.00").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        assertThat((Object) JsonPath.read(second, "$.data")).isEqualTo(JsonPath.read(first, "$.data"));
        assertThat(claimCount()).isEqualTo(before + 1);
    }

    @Test
    void 같은_키로_다른_내용을_보내면_422이고_청구가_생기지_않는다() throws Exception {
        requestCreate(key, POLICY_ID, "500000");
        int before = claimCount();

        requestCreate(key, POLICY_ID, "600000")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("IDEMPOTENCY_KEY_REUSED"));

        assertThat(claimCount()).isEqualTo(before);
    }

    @Test
    void 접수가_실패하면_키도_롤백되어_같은_키로_다시_시도할_수_있다() throws Exception {
        requestCreate(key, 999_999L, "500000").andExpect(status().isNotFound());

        requestCreate(key, POLICY_ID, "500000").andExpect(status().isCreated());
    }

    @Test
    void 키가_없거나_비었거나_너무_길면_400이다() throws Exception {
        postAs(CUSTOMER, "/api/v1/claims", "{\"policyId\": 1, \"claimAmount\": 500000}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
        requestCreate(" ", POLICY_ID, "500000").andExpect(status().isBadRequest());
        requestCreate("k".repeat(101), POLICY_ID, "500000").andExpect(status().isBadRequest());
    }

    @RepeatedTest(5)
    void 같은_키가_동시에_와도_청구는_한_건이고_모두_같은_번호를_받는다() throws Exception {
        int requests = 5;
        int before = claimCount();
        CyclicBarrier barrier = new CyclicBarrier(requests);
        List<Future<String>> results = new ArrayList<>();

        try (ExecutorService executor = Executors.newFixedThreadPool(requests)) {
            for (int i = 0; i < requests; i++) {
                results.add(executor.submit(() -> {
                    barrier.await();
                    return claimNoOf(requestCreate(key, POLICY_ID, "500000").andExpect(status().isCreated()));
                }));
            }
        }

        List<String> claimNos = new ArrayList<>();
        for (Future<String> result : results) {
            claimNos.add(result.get());
        }
        assertThat(claimNos).hasSize(requests).containsOnly(claimNos.get(0));
        assertThat(claimCount()).isEqualTo(before + 1);
    }

    private int claimCount() {
        return jdbcClient.sql("SELECT COUNT(*) FROM claim").query(Integer.class).single();
    }
}
