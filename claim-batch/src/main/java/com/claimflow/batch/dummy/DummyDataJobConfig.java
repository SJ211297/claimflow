package com.claimflow.batch.dummy;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersInvalidException;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** 성능 측정용 승인 청구를 만드는 Job. 로컬 DB에서만 실행된다. */
@Configuration
public class DummyDataJobConfig {

    public static final String JOB_NAME = "generateDummyData";
    public static final String COUNT = "count";
    private static final int MAX_COUNT = 1_000_000;

    @Bean
    Job generateDummyDataJob(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                             LocalDatabaseGuard guard, DummyDataTasklet dummyDataTasklet, DummyDataMapper mapper) {
        Step checkDatabase = new StepBuilder("checkLocalDatabase", jobRepository)
                .tasklet((contribution, context) -> {
                    guard.requireLocal();
                    return RepeatStatus.FINISHED;
                }, transactionManager)
                // 재시작할 때 DB 주소가 바뀌었을 수 있으므로 이미 성공했어도 다시 확인한다.
                .allowStartIfComplete(true)
                .build();
        Step createClaims = new StepBuilder("createClaims", jobRepository)
                .tasklet(dummyDataTasklet, transactionManager)
                .build();
        Step gatherStatistics = new StepBuilder("gatherStatistics", jobRepository)
                .tasklet((contribution, context) -> {
                    mapper.gatherStatistics();
                    return RepeatStatus.FINISHED;
                }, transactionManager)
                .build();
        return new JobBuilder(JOB_NAME, jobRepository)
                .validator(DummyDataJobConfig::validateCount)
                .start(checkDatabase)
                .next(createClaims)
                .next(gatherStatistics)
                .build();
    }

    @Bean
    @StepScope
    DummyDataTasklet dummyDataTasklet(DummyDataMapper mapper, @Value("#{jobParameters['count']}") int count,
                                      @Value("${dummy-data.batch-size}") int batchSize) {
        return new DummyDataTasklet(mapper, count, batchSize);
    }

    static void validateCount(JobParameters parameters) throws JobParametersInvalidException {
        String value = parameters == null ? null : parameters.getString(COUNT);
        try {
            int count = Integer.parseInt(String.valueOf(value));
            if (count >= 1 && count <= MAX_COUNT) {
                return;
            }
        } catch (NumberFormatException e) {
            // 아래에서 같은 안내로 거절한다.
        }
        throw new JobParametersInvalidException(
                "만들 건수가 필요합니다(1~%d). 예: count=500000, 입력값: %s".formatted(MAX_COUNT, value));
    }
}
