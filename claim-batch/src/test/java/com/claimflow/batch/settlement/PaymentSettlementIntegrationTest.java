package com.claimflow.batch.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobInstanceAlreadyCompleteException;
import org.springframework.batch.item.Chunk;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.oracle.OracleContainer;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimRepository;
import com.claimflow.claim.exception.OptimisticLockConflictException;

/** 실제 Oracle에서 정산 Job을 돌려 본다. 묶음 경계를 쉽게 만들려고 2건씩 처리한다. */
@Tag("integration")
@SpringBootTest(properties = {"spring.batch.job.enabled=false", "settlement.chunk-size=2"})
class PaymentSettlementIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class OracleConfig {

        // 로컬 .env에 Oracle Cloud 주소가 있어도 @ServiceConnection이 컨테이너 값으로 덮어쓴다.
        // 이 테스트는 테이블을 비우므로 실제 DB에 붙으면 안 된다.
        @Bean
        @ServiceConnection
        OracleContainer oracle() {
            return new OracleContainer("gvenzl/oracle-free:23.26.4-slim");
        }
    }

    @Autowired
    JobLauncher jobLauncher;
    @Autowired
    Job paymentSettlementJob;
    @Autowired
    SettlementWriter settlementWriter;
    @Autowired
    ClaimRepository claimRepository;
    @Autowired
    TransactionTemplate transactionTemplate;
    @Autowired
    JdbcClient jdbcClient;

    // 정산은 DB 전체의 승인 건을 처리하므로 테스트마다 비우고 시작한다.
    @BeforeEach
    void clearClaims() {
        for (String table : List.of("payment", "claim_status_history", "claim")) {
            jdbcClient.sql("DELETE FROM " + table).update();
        }
    }

    @Test
    void 승인된_청구만_지급되고_상태와_이력이_함께_저장된다() throws Exception {
        for (int i = 1; i <= 5; i++) {
            insertClaim("CL-A-" + i, "APPROVED", "45000" + i);
        }
        insertClaim("CL-REVIEW", "UNDER_REVIEW", null);
        insertClaim("CL-REJECTED", "REJECTED", null);

        JobExecution execution = settle("2026-01-01");

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(claimNosByStatus("PAID")).containsExactly("CL-A-1", "CL-A-2", "CL-A-3", "CL-A-4", "CL-A-5");
        assertThat(claimNosByStatus("UNDER_REVIEW")).containsExactly("CL-REVIEW");
        assertThat(claimNosByStatus("REJECTED")).containsExactly("CL-REJECTED");
        assertThat(count("payment p JOIN claim c ON c.id = p.claim_id WHERE p.amount = c.approved_amount"
                + " AND p.batch_job_id = " + execution.getId())).isEqualTo(5);
        assertThat(count("payment")).isEqualTo(5);
        assertThat(count("claim_status_history WHERE from_status = 'APPROVED' AND to_status = 'PAID'"
                + " AND actor = 'BATCH'")).isEqualTo(5);
    }

    @Test
    void 중간에_실패하면_그_묶음만_롤백되고_재시작하면_나머지만_지급한다() throws Exception {
        for (int i = 1; i <= 5; i++) {
            insertClaim("CL-R-" + i, "APPROVED", "100000");
        }
        // 4번 청구에 지급 내역을 미리 넣어, 두 번째 묶음(3, 4번)이 유니크 제약에 걸리게 한다.
        jdbcClient.sql("""
                INSERT INTO payment (claim_id, amount, paid_at, batch_job_id)
                SELECT id, 1, SYSTIMESTAMP, -1 FROM claim WHERE claim_no = 'CL-R-4'
                """).update();

        JobExecution failed = settle("2026-01-02");

        assertThat(failed.getStatus()).isEqualTo(BatchStatus.FAILED);
        assertThat(claimNosByStatus("PAID")).containsExactly("CL-R-1", "CL-R-2");
        assertThat(claimNosByStatus("APPROVED")).containsExactly("CL-R-3", "CL-R-4", "CL-R-5");
        assertThat(count("claim_status_history")).isEqualTo(2);

        jdbcClient.sql("DELETE FROM payment WHERE batch_job_id = -1").update();
        JobExecution restarted = settle("2026-01-02");

        assertThat(restarted.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(restarted.getJobInstance()).isEqualTo(failed.getJobInstance());
        assertThat(restarted.getStepExecutions()).singleElement()
                .satisfies(step -> assertThat(step.getWriteCount()).isEqualTo(3));
        assertThat(claimNosByStatus("PAID")).hasSize(5);
        assertThat(count("payment")).isEqualTo(5);
        assertThat(count("claim_status_history")).isEqualTo(5);
    }

    @Test
    void 성공한_정산일은_다시_실행할_수_없고_다음_정산일에는_새로_승인된_건만_지급한다() throws Exception {
        insertClaim("CL-D-1", "APPROVED", "100000");
        settle("2026-01-03");
        insertClaim("CL-D-2", "APPROVED", "200000");

        assertThatThrownBy(() -> settle("2026-01-03")).isInstanceOf(JobInstanceAlreadyCompleteException.class);
        assertThat(claimNosByStatus("APPROVED")).containsExactly("CL-D-2");

        settle("2026-01-04");
        assertThat(claimNosByStatus("PAID")).containsExactly("CL-D-1", "CL-D-2");
        assertThat(count("payment")).isEqualTo(2);
    }

    @Test
    void 읽은_뒤_다른_곳에서_청구가_바뀌면_묶음_전체를_저장하지_않는다() {
        insertClaim("CL-V-1", "APPROVED", "100000");
        insertClaim("CL-V-2", "APPROVED", "100000");
        SettlementProcessor processor = new SettlementProcessor(1L);
        Chunk<Settlement> chunk = new Chunk<>(processor.process(find("CL-V-1")), processor.process(find("CL-V-2")));

        jdbcClient.sql("UPDATE claim SET version = version + 1 WHERE claim_no = 'CL-V-2'").update();

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(tx -> settlementWriter.write(chunk)))
                .isInstanceOf(OptimisticLockConflictException.class)
                .hasMessageContaining("CL-V-2");
        assertThat(claimNosByStatus("APPROVED")).containsExactly("CL-V-1", "CL-V-2");
        assertThat(count("payment")).isZero();
    }

    private JobExecution settle(String settlementDate) throws Exception {
        return jobLauncher.run(paymentSettlementJob, new JobParametersBuilder()
                .addString(PaymentSettlementJobConfig.SETTLEMENT_DATE, settlementDate).toJobParameters());
    }

    private Claim find(String claimNo) {
        return claimRepository.findByClaimNo(claimNo).orElseThrow();
    }

    private void insertClaim(String claimNo, String status, String approvedAmount) {
        jdbcClient.sql("""
                        INSERT INTO claim (claim_no, policy_id, status, claim_amount, approved_amount, version)
                        VALUES (:claimNo, 1, :status, 500000, :approvedAmount, 2)
                        """)
                .param("claimNo", claimNo)
                .param("status", status)
                .param("approvedAmount", approvedAmount == null ? null : new BigDecimal(approvedAmount),
                        java.sql.Types.NUMERIC)
                .update();
    }

    private List<String> claimNosByStatus(String status) {
        return jdbcClient.sql("SELECT claim_no FROM claim WHERE status = :status ORDER BY id")
                .param("status", status).query(String.class).list();
    }

    private int count(String fromClause) {
        return jdbcClient.sql("SELECT COUNT(*) FROM " + fromClause).query(Integer.class).single();
    }
}
