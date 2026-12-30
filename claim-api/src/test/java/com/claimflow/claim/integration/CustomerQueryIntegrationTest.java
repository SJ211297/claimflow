package com.claimflow.claim.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import com.claimflow.claim.domain.ClaimRepository;
import com.jayway.jsonpath.JsonPath;

/** 고객 화면이 쓰는 조회 API. */
class CustomerQueryIntegrationTest extends IntegrationTestSupport {

    @Autowired
    ClaimRepository claimRepository;

    @Test
    void 내_계약만_나온다() throws Exception {
        // 다른 테스트가 계약을 더 만들 수 있어 전체 개수는 보지 않는다.
        getAs(CUSTOMER, "/api/v1/policies")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(POLICY_ID))
                .andExpect(jsonPath("$.data[0].productCode").value("HEALTH-STANDARD-01"))
                .andExpect(jsonPath("$.data[0].coverageAmount").value(50000000))
                .andExpect(jsonPath("$.data[0].active").value(true))
                .andExpect(jsonPath("$.data[*].productCode", not(hasItem("HEALTH-PREMIUM-01"))));
        getAs(OTHER_CUSTOMER, "/api/v1/policies")
                .andExpect(jsonPath("$.data[*].productCode", hasItem("HEALTH-PREMIUM-01")))
                .andExpect(jsonPath("$.data[*].productCode", not(hasItem("HEALTH-STANDARD-01"))));
    }

    @Test
    void 내_청구_목록은_최근_것부터_빠짐없이_나오고_남의_청구는_나오지_않는다() throws Exception {
        List<String> created = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            created.add(createClaim("1000"));
        }

        List<String> found = ownClaims(CUSTOMER);

        assertThat(found).doesNotHaveDuplicates().startsWith(created.get(2), created.get(1), created.get(0));
        assertThat(found).hasSize(jdbcClient.sql("""
                SELECT COUNT(*) FROM claim c JOIN policy p ON p.id = c.policy_id
                JOIN user_account u ON u.customer_id = p.customer_id WHERE u.username = 'customer1'
                """).query(Integer.class).single());
        assertThat(ownClaims(OTHER_CUSTOMER)).doesNotContainAnyElementsOf(found);
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "size=0", "size=101"})
    void 잘못된_목록_조건은_400이다(String query) throws Exception {
        getAs(CUSTOMER, "/api/v1/claims?" + query).andExpect(status().isBadRequest());
    }

    @Test
    void 보완_요청을_받으면_사유가_보이고_서류를_낼_수_있다() throws Exception {
        String claimNo = createClaimUnderReview("500000");
        getAs(CUSTOMER, "/api/v1/claims/" + claimNo).andExpect(jsonPath("$.data.canSubmitDocument").value(false));

        review(claimNo, "request-documents", "{\"reason\": \"영수증을 다시 내 주세요\"}");
        getAs(CUSTOMER, "/api/v1/claims/" + claimNo)
                .andExpect(jsonPath("$.data.canSubmitDocument").value(true))
                .andExpect(jsonPath("$.data.history[2].reason").value("영수증을 다시 내 주세요"));

        postAs(CUSTOMER, "/api/v1/claims/" + claimNo + "/documents", "{\"docType\": \"RECEIPT\"}")
                .andExpect(status().isCreated());
        getAs(CUSTOMER, "/api/v1/claims/" + claimNo)
                .andExpect(jsonPath("$.data.documents[*].docType", contains("RECEIPT")));
    }

    @Test
    void 서류는_청구마다_20개까지만_받는다() throws Exception {
        String claimNo = createClaim("500000");
        for (int i = 0; i < 20; i++) {
            postAs(CUSTOMER, "/api/v1/claims/" + claimNo + "/documents", "{\"docType\": \"ETC\"}").andExpect(status().isCreated());
        }

        postAs(CUSTOMER, "/api/v1/claims/" + claimNo + "/documents", "{\"docType\": \"ETC\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("TOO_MANY_DOCUMENTS"));
    }

    @Test
    void 하루_건수는_내_청구만_센다() throws Exception {
        createClaim("1000");
        long customerId = jdbcClient.sql("SELECT customer_id FROM user_account WHERE username = 'customer1'")
                .query(Long.class).single();

        assertThat(claimRepository.countByCustomerIdSince(customerId, LocalDate.now().atStartOfDay()))
                .isEqualTo(ownClaims(CUSTOMER).size());
        assertThat(claimRepository.countByCustomerIdSince(customerId, LocalDateTime.now().plusMinutes(1))).isZero();
        assertThat(claimRepository.countByCustomerIdSince(-1L, LocalDate.now().atStartOfDay())).isZero();
    }

    @Test
    void 진행_과정에_심사자_이름과_내부용_사유는_나오지_않는다() throws Exception {
        String claimNo = createClaimUnderReview("500000");
        review(claimNo, "reject", "{\"reason\": \"보장하지 않는 항목입니다\"}");

        getAs(CUSTOMER, "/api/v1/claims/" + claimNo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.history[*].status", contains("RECEIVED", "UNDER_REVIEW", "REJECTED")))
                .andExpect(jsonPath("$.data.history[1].reason").isEmpty())
                .andExpect(jsonPath("$.data.history[2].reason").value("보장하지 않는 항목입니다"))
                .andExpect(content().string(not(containsString(REVIEWER))))
                .andExpect(content().string(not(containsString("actor"))));
    }

    private List<String> ownClaims(String username) throws Exception {
        List<String> found = new ArrayList<>();
        boolean hasNext = true;
        for (int page = 0; hasNext; page++) {
            String json = getAs(username, "/api/v1/claims?size=2&page=" + page)
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            found.addAll(JsonPath.read(json, "$.data.items[*].claimNo"));
            hasNext = JsonPath.read(json, "$.data.hasNext");
        }
        return found;
    }
}
