package com.claimflow.claim.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

/** 고객이 만든 토큰으로 AI 비서가 조회하는 과정을 DB까지 확인한다. */
class AgentTokenIntegrationTest extends IntegrationTestSupport {

    @AfterEach
    void removeTokens() {
        jdbcClient.sql("DELETE FROM agent_token").update();
    }

    @Test
    void 토큰으로_내_청구를_조회하면_AI_비서로_기록된다() throws Exception {
        String claimNo = createClaim("500000");
        String token = issue(CUSTOMER);

        getWith(token, "/api/v1/claims").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].claimNo", hasItem(claimNo)));
        getWith(token, "/api/v1/claims/" + claimNo).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"))
                .andExpect(content().string(not(containsString("900230-1234567"))));
        getAs(CUSTOMER, "/api/v1/claims/" + claimNo).andExpect(status().isOk());

        assertThat(jdbcClient.sql("SELECT channel || ' ' || actor FROM audit_log WHERE target = :no ORDER BY id")
                .param("no", claimNo).query(String.class).list())
                .containsExactly("AI_AGENT customer1", "WEB customer1");
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM audit_log WHERE action = 'LIST_OWN_CLAIMS' AND channel = 'AI_AGENT'")
                .query(Integer.class).single()).isPositive();
    }

    @Test
    void 남의_청구는_없는_청구처럼_404다() throws Exception {
        String claimNo = createClaim("500000");

        getWith(issue(OTHER_CUSTOMER), "/api/v1/claims/" + claimNo).andExpect(status().isNotFound());
    }

    @Test
    void 토큰으로_접수를_시도하면_막히고_기록이_남는다() throws Exception {
        String token = issue(CUSTOMER);
        int before = claims();

        mockMvc.perform(post("/api/v1/claims").header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", UUID.randomUUID().toString()).contentType("application/json")
                        .content("{\"policyId\": 1, \"claimAmount\": 1000}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("AGENT_READ_ONLY"));

        assertThat(claims()).isEqualTo(before);
        assertThat(jdbcClient.sql("""
                SELECT COUNT(*) FROM audit_log WHERE action = 'AGENT_DENIED' AND result = 'FAILURE'
                AND channel = 'AI_AGENT' AND actor = 'customer1' AND target = 'POST /api/v1/claims'
                """).query(Integer.class).single()).isPositive();
    }

    @Test
    void 원본_토큰은_발급할_때_한_번만_보이고_DB에는_해시만_남는다() throws Exception {
        String token = issue(CUSTOMER);

        assertThat(token).startsWith("cfa_").hasSize(47);
        String saved = jdbcClient.sql("SELECT token_hash FROM agent_token").query(String.class).single();
        assertThat(saved).hasSize(64).isNotEqualTo(token);
        getAs(CUSTOMER, "/api/v1/agent-tokens").andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("내 비서"))
                .andExpect(jsonPath("$.data[0].lastUsedAt").isEmpty())
                .andExpect(content().string(not(containsString(token))))
                .andExpect(content().string(not(containsString(saved))));

        getWith(token, "/api/v1/claims").andExpect(status().isOk());
        getAs(CUSTOMER, "/api/v1/agent-tokens").andExpect(jsonPath("$.data[0].lastUsedAt").isNotEmpty());
    }

    @Test
    void 주인만_폐기할_수_있고_폐기하면_바로_막힌다() throws Exception {
        String token = issue(CUSTOMER);
        long id = jdbcClient.sql("SELECT id FROM agent_token").query(Long.class).single();

        revoke(OTHER_CUSTOMER, id).andExpect(status().isNotFound());
        getWith(token, "/api/v1/claims").andExpect(status().isOk());

        revoke(CUSTOMER, id).andExpect(status().isOk());
        getWith(token, "/api/v1/claims").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_AGENT_TOKEN"));
        getAs(CUSTOMER, "/api/v1/agent-tokens").andExpect(jsonPath("$.data").isEmpty());
        revoke(CUSTOMER, id).andExpect(status().isNotFound());
    }

    @Test
    void 만료된_토큰은_쓸_수_없다() throws Exception {
        String token = issue(CUSTOMER);
        jdbcClient.sql("UPDATE agent_token SET expires_at = created_at").update();

        getWith(token, "/api/v1/claims").andExpect(status().isUnauthorized());
    }

    @Test
    void 토큰은_다섯_개까지만_만들고_하나를_폐기하면_다시_만들_수_있다() throws Exception {
        for (int i = 0; i < 5; i++) {
            issue(CUSTOMER);
        }

        requestIssue(CUSTOMER, "하나 더").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("TOO_MANY_AGENT_TOKENS"));
        requestIssue(CUSTOMER, " ").andExpect(status().isBadRequest());
        issue(OTHER_CUSTOMER);

        revoke(CUSTOMER, jdbcClient.sql("SELECT MIN(id) FROM agent_token").query(Long.class).single());
        issue(CUSTOMER);
    }

    private int claims() {
        return jdbcClient.sql("SELECT COUNT(*) FROM claim").query(Integer.class).single();
    }

    private ResultActions requestIssue(String username, String name) throws Exception {
        return postAs(username, "/api/v1/agent-tokens", "{\"name\": \"%s\"}".formatted(name));
    }

    private String issue(String username) throws Exception {
        return JsonPath.read(requestIssue(username, "내 비서").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.data.token");
    }

    private ResultActions revoke(String username, long id) throws Exception {
        return mockMvc.perform(delete("/api/v1/agent-tokens/" + id).with(as(username)).with(csrf()));
    }

    private ResultActions getWith(String token, String path) throws Exception {
        return mockMvc.perform(get(path).header("Authorization", "Bearer " + token));
    }
}
