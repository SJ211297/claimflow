package com.claimflow.claim.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

class ReviewListAndDocumentIntegrationTest extends IntegrationTestSupport {

    private static final String REVIEW_CLAIMS = "/api/v1/review/claims";

    @Test
    void 심사_목록을_끝까지_넘기면_접수_순서대로_빠짐없이_한_번씩_나온다() throws Exception {
        List<String> created = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            created.add(createClaimUnderReview("1000"));
        }
        createClaim("1000"); // RECEIVED라 목록에 나오면 안 된다

        List<String> found = new ArrayList<>();
        boolean hasNext = true;
        for (int page = 0; hasNext; page++) {
            String json = mockMvc.perform(get(REVIEW_CLAIMS + "?status=UNDER_REVIEW&size=2&page=" + page))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.items[*].status", everyItem(is("UNDER_REVIEW"))))
                    .andReturn().getResponse().getContentAsString();
            found.addAll(JsonPath.read(json, "$.data.items[*].claimNo"));
            hasNext = JsonPath.read(json, "$.data.hasNext");
        }

        assertThat(found).doesNotHaveDuplicates().containsSubsequence(created);
        assertThat(found).hasSize(jdbcClient.sql("SELECT COUNT(*) FROM claim WHERE status = 'UNDER_REVIEW'")
                .query(Integer.class).single());
    }

    @ParameterizedTest
    @ValueSource(strings = {"status=UNKNOWN", "page=-1", "size=0", "size=101"})
    void 잘못된_목록_조건은_400이다(String query) throws Exception {
        mockMvc.perform(get(REVIEW_CLAIMS + "?" + query))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void 보완_서류를_제출하면_기록만_되고_상태는_그대로다() throws Exception {
        String claimNo = createClaim("500000");
        review(claimNo, "request-documents", "{\"actor\": \"REVIEWER-1\", \"reason\": \"진단서 누락\"}");

        submit(claimNo, "DIAGNOSIS")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.docType").value("DIAGNOSIS"))
                .andExpect(jsonPath("$.data.source").value("CUSTOMER"));

        mockMvc.perform(get("/api/v1/claims/" + claimNo))
                .andExpect(jsonPath("$.data.status").value("DOC_REQUESTED"));
        assertThat(documentCount(claimNo)).isEqualTo(1);
    }

    @Test
    void 심사중에는_서류를_제출할_수_없다() throws Exception {
        String claimNo = createClaimUnderReview("500000");

        submit(claimNo, "DIAGNOSIS")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DOCUMENT_NOT_ACCEPTED"));

        assertThat(documentCount(claimNo)).isZero();
    }

    @Test
    void 모르는_서류_종류는_400이고_없는_청구는_404다() throws Exception {
        submit(createClaim("500000"), "UNKNOWN").andExpect(status().isBadRequest());
        submit("CL-00000000-000000", "DIAGNOSIS").andExpect(status().isNotFound());
    }

    private ResultActions submit(String claimNo, String docType)
            throws Exception {
        return postJson("/api/v1/claims/" + claimNo + "/documents", "{\"docType\": \"" + docType + "\"}");
    }

    private int documentCount(String claimNo) {
        return jdbcClient.sql("""
                        SELECT COUNT(*) FROM claim_document d JOIN claim c ON c.id = d.claim_id
                        WHERE c.claim_no = :claimNo
                        """)
                .param("claimNo", claimNo).query(Integer.class).single();
    }
}
