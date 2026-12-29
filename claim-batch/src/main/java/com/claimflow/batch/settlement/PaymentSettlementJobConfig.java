package com.claimflow.batch.settlement;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersInvalidException;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimRepository;

/**
 * 승인된 청구를 지급 처리하는 Job. 정산일(settlementDate) 하나가 Job 하나다.
 * 같은 정산일로 다시 실행하면 실패했던 경우에는 이어서 처리하고, 이미 성공했다면 Spring Batch가 거절한다.
 */
@Configuration
public class PaymentSettlementJobConfig {

    public static final String JOB_NAME = "paymentSettlement";
    static final String SETTLEMENT_DATE = "settlementDate";

    @Bean
    Job paymentSettlementJob(JobRepository jobRepository, Step paymentSettlementStep) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .validator(PaymentSettlementJobConfig::validateSettlementDate)
                .start(paymentSettlementStep)
                .build();
    }

    @Bean
    Step paymentSettlementStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                               ApprovedClaimReader reader, SettlementProcessor processor, SettlementWriter writer,
                               @Value("${settlement.chunk-size}") int chunkSize) {
        return new StepBuilder("paymentSettlementStep", jobRepository)
                .<Claim, Settlement>chunk(chunkSize, transactionManager)
                .reader(reader)
                .processor(processor)
                .writer(writer)
                .build();
    }

    // 읽은 위치와 실행 번호는 실행마다 달라야 하므로, 앱이 아니라 Step이 시작할 때 새로 만든다.
    @Bean
    @StepScope
    ApprovedClaimReader approvedClaimReader(ClaimRepository claimRepository,
                                            @Value("${settlement.chunk-size}") int chunkSize) {
        return new ApprovedClaimReader(claimRepository, chunkSize);
    }

    @Bean
    @StepScope
    SettlementProcessor settlementProcessor(@Value("#{stepExecution.jobExecutionId}") long jobExecutionId) {
        return new SettlementProcessor(jobExecutionId);
    }

    static void validateSettlementDate(JobParameters parameters) throws JobParametersInvalidException {
        String value = parameters == null ? null : parameters.getString(SETTLEMENT_DATE);
        if (value == null) {
            throw new JobParametersInvalidException("정산일이 필요합니다. 예: settlementDate=2026-12-29");
        }
        try {
            LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw new JobParametersInvalidException("정산일 형식이 올바르지 않습니다(yyyy-MM-dd): " + value);
        }
    }
}
