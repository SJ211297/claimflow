package com.claimflow.batch.reconcile;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.launch.support.RunIdIncrementer;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** 멈춘 병원 요청을 찾아 맞추는 Job. 몇 번을 실행해도 안전하므로 정산과 달리 날짜 없이 언제든 실행한다. */
@Configuration
public class ReconcileJobConfig {

    public static final String JOB_NAME = "reconcileOutbox";

    @Bean
    Job reconcileOutboxJob(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                           ReconcileTasks tasks) {
        return new JobBuilder(JOB_NAME, jobRepository)
                // 같은 파라미터로는 한 번만 실행되므로, 실행할 때마다 번호를 올려 준다.
                .incrementer(new RunIdIncrementer())
                .start(step("reviveExhausted", tasks::reviveExhausted, jobRepository, transactionManager))
                .next(step("createMissing", tasks::createMissing, jobRepository, transactionManager))
                .next(step("reportUnresolved", tasks::reportUnresolved, jobRepository, transactionManager))
                .build();
    }

    private static Step step(String name, Tasklet tasklet, JobRepository jobRepository,
                             PlatformTransactionManager transactionManager) {
        return new StepBuilder(name, jobRepository).tasklet(tasklet, transactionManager).build();
    }
}
