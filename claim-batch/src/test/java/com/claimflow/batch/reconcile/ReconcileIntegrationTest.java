package com.claimflow.batch.reconcile;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.claimflow.batch.OracleTestConfig;

@Tag("integration")
@SpringBootTest(properties = {"spring.batch.job.enabled=false", "reconcile.batch-size=2"})
@Import(OracleTestConfig.class)
class ReconcileIntegrationTest {

    @Autowired
    JobLauncher jobLauncher;
    @Autowired
    Job reconcileOutboxJob;
    @Autowired
    JdbcClient jdbcClient;

    @BeforeEach
    void clear() {
        for (String table : List.of("outbox_event", "claim_document", "claim")) {
            jdbcClient.sql("DELETE FROM " + table).update();
        }
    }

    @Test
    void 재시도를_다_쓴_요청만_되살리고_나머지는_확인이_필요하다고_남긴다() throws Exception {
        insertFailed("CL-EXHAUSTED", "RECEIVED", "EXHAUSTED", 0);
        insertFailed("CL-REJECTED", "RECEIVED", "REJECTED", 0);
        insertFailed("CL-TOO-MANY", "UNDER_REVIEW", "EXHAUSTED", 3);
        insertFailed("CL-APPROVED", "APPROVED", "EXHAUSTED", 0);
        String requestId = event("CL-EXHAUSTED").requestId();

        Map<String, StepExecution> steps = reconcile();

        EventRow revived = event("CL-EXHAUSTED");
        assertThat(revived.status()).isEqualTo("PENDING");
        assertThat(revived.retryCount()).isZero();
        assertThat(revived.reconcileCount()).isEqualTo(1);
        assertThat(revived.requestId()).isEqualTo(requestId);
        assertThat(List.of(event("CL-REJECTED").status(), event("CL-TOO-MANY").status(), event("CL-APPROVED").status()))
                .containsOnly("FAILED");
        assertThat(steps.get("reviveExhausted").getWriteCount()).isEqualTo(1);
        assertThat(steps.get("reportUnresolved").getExitStatus().getExitDescription())
                .contains("[CL-REJECTED, CL-TOO-MANY]");
    }

    @Test
    void 요청_기록이_없는_오래된_청구에만_요청을_만들고_다시_돌려도_늘지_않는다() throws Exception {
        LocalDateTime old = LocalDateTime.now().minusHours(2);
        for (int i = 1; i <= 5; i++) {
            insertClaim("CL-MISSING-" + i, "RECEIVED", old);
        }
        insertClaim("CL-RECENT", "RECEIVED", LocalDateTime.now());
        insertClaim("CL-PAID", "PAID", old);
        insertClaim("CL-HAS-DOC", "UNDER_REVIEW", old);
        jdbcClient.sql("""
                INSERT INTO claim_document (claim_id, doc_type, source)
                SELECT id, 'DIAGNOSIS', 'HOSPITAL' FROM claim WHERE claim_no = 'CL-HAS-DOC'
                """).update();

        assertThat(reconcile().get("createMissing").getWriteCount()).isEqualTo(5);
        assertThat(reconcile().get("createMissing").getWriteCount()).isZero();

        assertThat(jdbcClient.sql("""
                SELECT c.claim_no FROM outbox_event e JOIN claim c ON c.id = e.aggregate_id
                WHERE e.status = 'PENDING' ORDER BY c.id
                """).query(String.class).list())
                .containsExactly("CL-MISSING-1", "CL-MISSING-2", "CL-MISSING-3", "CL-MISSING-4", "CL-MISSING-5");
        assertThat(jdbcClient.sql("SELECT payload FROM outbox_event ORDER BY id FETCH FIRST 1 ROWS ONLY")
                .query(String.class).single()).isEqualTo("{\"claimNo\":\"CL-MISSING-1\",\"docType\":\"DIAGNOSIS\"}");
    }

    @Test
    void 처리가_오래_밀린_요청이_있으면_워커를_확인하도록_남긴다() throws Exception {
        insertFailed("CL-STUCK", "RECEIVED", "EXHAUSTED", 0);
        jdbcClient.sql("""
                UPDATE outbox_event SET status = 'PENDING', next_retry_at = TIMESTAMP '2000-01-01 00:00:00'
                """).update();

        assertThat(reconcile().get("reportUnresolved").getExitStatus().getExitDescription()).contains("밀린 요청 1건");
    }

    private Map<String, StepExecution> reconcile() throws Exception {
        JobExecution execution = jobLauncher.run(reconcileOutboxJob,
                new JobParametersBuilder().addString("test", UUID.randomUUID().toString()).toJobParameters());
        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        return execution.getStepExecutions().stream()
                .collect(Collectors.toMap(StepExecution::getStepName, Function.identity()));
    }

    private void insertClaim(String claimNo, String status, LocalDateTime createdAt) {
        jdbcClient.sql("""
                        INSERT INTO claim (claim_no, policy_id, status, claim_amount, created_at)
                        VALUES (:claimNo, 1, :status, 500000, :createdAt)
                        """)
                .param("claimNo", claimNo).param("status", status).param("createdAt", createdAt).update();
    }

    private void insertFailed(String claimNo, String claimStatus, String failureType, int reconcileCount) {
        insertClaim(claimNo, claimStatus, LocalDateTime.now());
        jdbcClient.sql("""
                        INSERT INTO outbox_event (request_id, aggregate_id, event_type, payload, status,
                                                  failure_type, retry_count, reconcile_count)
                        SELECT :requestId, id, 'HOSPITAL_DOCUMENT_REQUESTED', '{}', 'FAILED', :failureType, 8, :reconcileCount
                        FROM claim WHERE claim_no = :claimNo
                        """)
                .param("requestId", UUID.randomUUID().toString()).param("failureType", failureType)
                .param("reconcileCount", reconcileCount).param("claimNo", claimNo).update();
    }

    private EventRow event(String claimNo) {
        return jdbcClient.sql("""
                        SELECT e.request_id, e.status, e.retry_count, e.reconcile_count
                        FROM outbox_event e JOIN claim c ON c.id = e.aggregate_id WHERE c.claim_no = :claimNo
                        """)
                .param("claimNo", claimNo).query(EventRow.class).single();
    }

    record EventRow(String requestId, String status, int retryCount, int reconcileCount) {
    }
}
