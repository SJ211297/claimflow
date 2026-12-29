package com.claimflow.batch.dummy;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import org.springframework.batch.core.StepContribution;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.item.ExecutionContext;
import org.springframework.batch.repeat.RepeatStatus;

/**
 * 승인된 청구를 batchSize건씩 만든다. execute() 한 번이 트랜잭션 하나다.
 * 만든 건수를 같은 트랜잭션에 기록하므로, 중간에 멈춰도 재시작하면 모자란 만큼만 만든다.
 */
public class DummyDataTasklet implements Tasklet {

    private static final String CREATED = "created";

    private final DummyDataMapper mapper;
    private final int totalCount;
    private final int batchSize;

    public DummyDataTasklet(DummyDataMapper mapper, int totalCount, int batchSize) {
        this.mapper = mapper;
        this.totalCount = totalCount;
        this.batchSize = batchSize;
    }

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        ExecutionContext context = chunkContext.getStepContext().getStepExecution().getExecutionContext();
        int created = context.getInt(CREATED, 0);
        int size = Math.min(batchSize, totalCount - created);
        if (size > 0) {
            long lastId = mapper.maxClaimId();
            mapper.insertApprovedClaims(
                    LocalDate.now(ZoneId.of("Asia/Seoul")).format(DateTimeFormatter.BASIC_ISO_DATE), size);
            mapper.insertHistories(lastId);
            context.putInt(CREATED, created + size);
            contribution.incrementWriteCount(size);
        }
        return RepeatStatus.continueIf(created + size < totalCount);
    }
}
