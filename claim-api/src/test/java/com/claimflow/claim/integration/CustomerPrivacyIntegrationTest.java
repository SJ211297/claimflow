package com.claimflow.claim.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.claimflow.claim.application.DummyRrnInitializer;
import com.claimflow.claim.infrastructure.persistence.CustomerRepository;

class CustomerPrivacyIntegrationTest extends IntegrationTestSupport {

    @Autowired
    CustomerRepository customerRepository;

    @Autowired
    DummyRrnInitializer dummyRrnInitializer;

    @Test
    void 청구_상세의_고객_정보는_가려져_나온다() throws Exception {
        String claimNo = createClaim("500000");

        mockMvc.perform(get("/api/v1/claims/" + claimNo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.claimNo").value(claimNo))
                .andExpect(jsonPath("$.data.customer.name").value("김*상"))
                .andExpect(jsonPath("$.data.customer.rrn").value("900230-1******"))
                .andExpect(jsonPath("$.data.customer.phone").value("010-****-0001"))
                .andExpect(content().string(not(containsString("234567"))));
    }

    @Test
    void 주민번호는_DB에_암호문으로만_저장되고_앱을_다시_시작해도_바뀌지_않는다() {
        List<String> stored = storedRrns();

        assertThat(stored).hasSize(2).doesNotContainNull()
                .noneMatch(value -> value.contains("900230") || value.contains("850230"));
        assertThat(customerRepository.findByPolicyId(POLICY_ID).orElseThrow().rrn()).isEqualTo("900230-1234567");

        dummyRrnInitializer.run(null);
        assertThat(storedRrns()).isEqualTo(stored);
    }

    @Test
    void 멱등성_처리를_위해_저장하는_접수_응답에는_고객_정보가_없다() throws Exception {
        String key = UUID.randomUUID().toString();
        requestCreate(key, POLICY_ID, "500000").andExpect(jsonPath("$.data.customer").doesNotExist());

        assertThat(jdbcClient.sql("SELECT response_body FROM idempotency_key WHERE idem_key = :key")
                .param("key", key).query(String.class).single()).doesNotContain("customer", "900230", "010-");
    }

    private List<String> storedRrns() {
        return jdbcClient.sql("SELECT rrn_encrypted FROM customer ORDER BY id").query(String.class).list();
    }
}
