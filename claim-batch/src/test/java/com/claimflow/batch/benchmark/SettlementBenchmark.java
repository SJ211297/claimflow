package com.claimflow.batch.benchmark;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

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
import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimRepository;
import com.claimflow.claim.domain.ClaimStatus;

/**
 * 대용량 정산 성능 측정. 평소 테스트에는 포함하지 않고 ./gradlew :claim-batch:benchmark 로만 실행한다.
 * 빠르기에 합격 기준을 두지 않고, 측정한 숫자와 정산 결과가 정확한지만 확인한다.
 */
@Tag("benchmark")
@SpringBootTest(properties = "spring.batch.job.enabled=false")
@Import(OracleTestConfig.class)
class SettlementBenchmark {

    private static final int PAGE_SIZE = 1_000;
    private static final int LAST_PAGES = 10;

    private final int totalCount = Integer.getInteger("benchmark.count", 500_000);

    @Autowired
    JobLauncher jobLauncher;
    @Autowired
    Job generateDummyDataJob;
    @Autowired
    Job paymentSettlementJob;
    @Autowired
    ClaimRepository claimRepository;
    @Autowired
    JdbcClient jdbcClient;

    @Test
    void 더미_데이터를_만들고_읽기_방식과_정산_시간을_잰다() throws Exception {
        JobExecution generated = run(generateDummyDataJob, "count", String.valueOf(totalCount));

        // 먼저 읽는 쪽이 디스크에서 읽느라 불리하지 않도록, 재기 전에 한 번 끝까지 읽어 DB 캐시를 채운다.
        readByKeyset();
        ReadResult keyset = readByKeyset();
        ReadResult offset = readByOffset();

        JobExecution settled = run(paymentSettlementJob, "settlementDate", "2026-01-01");
        StepExecution step = settled.getStepExecutions().iterator().next();
        double seconds = seconds(settled);

        assertThat(step.getWriteCount()).isEqualTo(totalCount);
        assertThat(count("payment p JOIN claim c ON c.id = p.claim_id"
                + " WHERE c.status = 'PAID' AND p.amount = c.approved_amount")).isEqualTo(totalCount);
        assertThat(count("claim_status_history WHERE to_status = 'PAID'")).isEqualTo(totalCount);
        assertThat(count("claim WHERE status = 'APPROVED'")).isZero();

        writeReport(List.of(
                "| 항목 | 결과 |",
                "|---|---|",
                "| 청구 건수 | %,d |".formatted(totalCount),
                "| 배치 최대 힙 | %,d MB |".formatted(Runtime.getRuntime().maxMemory() / 1024 / 1024),
                "| 더미 데이터 생성 | %.1f초 |".formatted(seconds(generated)),
                "| 정산 | %.1f초 (초당 %,.0f건) |".formatted(seconds, totalCount / seconds),
                "| 전체 읽기: 키셋 | %.1f초 (마지막 %d페이지 평균 %.1fms) |"
                        .formatted(keyset.totalSeconds(), LAST_PAGES, keyset.lastPagesMillis()),
                "| 전체 읽기: OFFSET | %.1f초 (마지막 %d페이지 평균 %.1fms) |"
                        .formatted(offset.totalSeconds(), LAST_PAGES, offset.lastPagesMillis())));
    }

    private ReadResult readByKeyset() {
        long[] lastId = {0};
        return readAll(page -> {
            List<Claim> claims = claimRepository.findByStatusAfterId(ClaimStatus.APPROVED, lastId[0], PAGE_SIZE);
            lastId[0] = claims.get(claims.size() - 1).getId();
            return claims;
        });
    }

    private ReadResult readByOffset() {
        return readAll(page -> claimRepository.findByStatus(ClaimStatus.APPROVED, (long) page * PAGE_SIZE, PAGE_SIZE));
    }

    private ReadResult readAll(PageReader reader) {
        int pages = (totalCount + PAGE_SIZE - 1) / PAGE_SIZE;
        int read = 0;
        long totalNanos = 0;
        long lastPagesNanos = 0;
        for (int page = 0; page < pages; page++) {
            long start = System.nanoTime();
            read += reader.read(page).size();
            long elapsed = System.nanoTime() - start;
            totalNanos += elapsed;
            if (page >= pages - LAST_PAGES) {
                lastPagesNanos += elapsed;
            }
        }
        assertThat(read).isEqualTo(totalCount);
        return new ReadResult(totalNanos / 1e9, lastPagesNanos / 1e6 / Math.min(LAST_PAGES, pages));
    }

    private JobExecution run(Job job, String name, String value) throws Exception {
        JobExecution execution = jobLauncher.run(job, new JobParametersBuilder().addString(name, value).toJobParameters());
        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        return execution;
    }

    private static double seconds(JobExecution execution) {
        return Duration.between(execution.getStartTime(), execution.getEndTime()).toMillis() / 1000.0;
    }

    private int count(String fromClause) {
        return jdbcClient.sql("SELECT COUNT(*) FROM " + fromClause).query(Integer.class).single();
    }

    private static void writeReport(List<String> lines) throws Exception {
        Path report = Path.of("build", "benchmark", "result.md");
        Files.createDirectories(report.getParent());
        Files.write(report, lines);
        lines.forEach(System.out::println);
    }

    private interface PageReader {
        List<Claim> read(int page);
    }

    private record ReadResult(double totalSeconds, double lastPagesMillis) {
    }
}
