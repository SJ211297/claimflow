package com.claimflow.claim.integration;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import com.claimflow.claim.application.ClaimNoGenerator;

class ClaimNoIntegrationTest extends IntegrationTestSupport {

    @Autowired
    ClaimNoGenerator claimNoGenerator;

    @Autowired
    TransactionTemplate transactionTemplate;

    // MyBatis 1차 캐시가 켜져 있으면 같은 트랜잭션에서 같은 번호가 나온다.
    @Test
    void 같은_트랜잭션에서_연속으로_발급해도_번호가_다르다() {
        transactionTemplate.executeWithoutResult(status -> {
            String first = claimNoGenerator.next();
            String second = claimNoGenerator.next();

            assertThat(first).matches("CL-\\d{8}-\\d{6,}");
            assertThat(second).isNotEqualTo(first);
        });
    }
}
