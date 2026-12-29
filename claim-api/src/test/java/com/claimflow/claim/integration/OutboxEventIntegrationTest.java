package com.claimflow.claim.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class OutboxEventIntegrationTest extends IntegrationTestSupport {

    @Test
    void 접수하면_병원에_요청할_이벤트가_함께_저장되고_바로_처리할_수_있다() throws Exception {
        String claimNo = createClaim("500000");

        Map<String, Object> event = jdbcClient.sql("""
                        SELECT e.status, e.event_type, e.payload,
                               CASE WHEN e.next_retry_at <= SYS_EXTRACT_UTC(SYSTIMESTAMP) THEN 'Y' ELSE 'N' END AS due
                        FROM outbox_event e JOIN claim c ON c.id = e.aggregate_id WHERE c.claim_no = :claimNo
                        """)
                .param("claimNo", claimNo).query().singleRow();

        assertThat(event.get("STATUS")).isEqualTo("PENDING");
        assertThat(event.get("EVENT_TYPE")).isEqualTo("HOSPITAL_DOCUMENT_REQUESTED");
        assertThat(event.get("PAYLOAD")).isEqualTo("{\"claimNo\":\"%s\",\"docType\":\"DIAGNOSIS\"}".formatted(claimNo));
        assertThat(event.get("DUE")).isEqualTo("Y");
    }

    @Test
    void 같은_키로_두_번_접수해도_이벤트는_한_건이고_실패한_접수는_이벤트를_남기지_않는다() throws Exception {
        int before = eventCount();
        String key = UUID.randomUUID().toString();

        requestCreate(key, POLICY_ID, "500000");
        requestCreate(key, POLICY_ID, "500000");
        requestCreate(999_999L, "500000");

        assertThat(eventCount()).isEqualTo(before + 1);
    }

    private int eventCount() {
        return jdbcClient.sql("SELECT COUNT(*) FROM outbox_event").query(Integer.class).single();
    }
}
