package com.claimflow.batch.dummy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.claimflow.batch.OracleTestConfig;

@Tag("integration")
@SpringBootTest(properties = {"spring.batch.job.enabled=false", "settlement.chunk-size=2", "dummy-data.batch-size=10"})
@Import(OracleTestConfig.class)
class DummyDataIntegrationTest {

    @Autowired
    JobLauncher jobLauncher;
    @Autowired
    Job generateDummyDataJob;
    @Autowired
    JdbcClient jdbcClient;

    @Test
    void 나누어_떨어지지_않는_건수도_정확히_만들고_이력을_남긴다() throws Exception {
        long lastId = count("SELECT NVL(MAX(id), 0) FROM claim");

        JobExecution execution = jobLauncher.run(generateDummyDataJob,
                new JobParametersBuilder().addString(DummyDataJobConfig.COUNT, "25").toJobParameters());

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(count("SELECT COUNT(*) FROM claim WHERE status = 'APPROVED' AND approved_amount <= claim_amount"
                + " AND REGEXP_LIKE(claim_no, '^CL-[0-9]{8}-[0-9]{6,}$') AND id > " + lastId)).isEqualTo(25);
        assertThat(count("SELECT COUNT(DISTINCT claim_id) FROM claim_status_history"
                + " WHERE actor = 'DUMMY' AND claim_id > " + lastId)).isEqualTo(25);
        assertThat(count("SELECT COUNT(*) FROM claim_status_history WHERE claim_id > " + lastId)).isEqualTo(25);
    }

    private long count(String sql) {
        return jdbcClient.sql(sql).query(Long.class).single();
    }
}
