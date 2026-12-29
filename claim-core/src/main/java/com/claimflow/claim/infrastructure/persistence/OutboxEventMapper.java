package com.claimflow.claim.infrastructure.persistence;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.claimflow.claim.outbox.OutboxEvent;

/** 아래 UPDATE는 모두 version이 일치할 때만 반영되고, 다른 워커가 먼저 맡았다면 0을 돌려준다. */
@Mapper
public interface OutboxEventMapper {

    void insert(@Param("requestId") String requestId, @Param("aggregateId") Long aggregateId,
                @Param("eventType") String eventType, @Param("payload") String payload);

    List<OutboxEvent> findDue(@Param("limit") int limit);

    int acquire(@Param("id") Long id, @Param("version") long version, @Param("leaseSeconds") long leaseSeconds);

    int markDone(@Param("id") Long id, @Param("version") long version);

    int scheduleRetry(@Param("id") Long id, @Param("version") long version,
                      @Param("delaySeconds") long delaySeconds, @Param("error") String error);

    int markFailed(@Param("id") Long id, @Param("version") long version, @Param("error") String error);
}
