package com.claimflow.claim.infrastructure.persistence;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.claimflow.claim.domain.ClaimStatus;
import com.claimflow.claim.outbox.OutboxEvent;
import com.claimflow.claim.outbox.OutboxFailureType;

/** 워커가 쓰는 UPDATE(acquire, markDone, scheduleRetry, markFailed)는 version이 일치할 때만 반영되고, 다른 워커가 먼저 맡았다면 0을 돌려준다. */
@Mapper
public interface OutboxEventMapper {

    void insert(@Param("requestId") String requestId, @Param("aggregateId") Long aggregateId,
                @Param("eventType") String eventType, @Param("payload") String payload);

    List<OutboxEvent> findDue(@Param("limit") int limit);

    int acquire(@Param("id") Long id, @Param("version") long version, @Param("leaseSeconds") long leaseSeconds);

    int markDone(@Param("id") Long id, @Param("version") long version);

    int scheduleRetry(@Param("id") Long id, @Param("version") long version,
                      @Param("delaySeconds") long delaySeconds, @Param("error") String error);

    int markFailed(@Param("id") Long id, @Param("version") long version,
                   @Param("failureType") OutboxFailureType failureType, @Param("error") String error);

    /** 재시도를 다 써서 포기한 이벤트를 다시 처리하게 한다. 요청 ID는 그대로 두어 병원이 중복을 알아볼 수 있다. */
    int reviveExhausted(@Param("claimStatuses") List<ClaimStatus> claimStatuses,
                        @Param("maxRevivals") int maxRevivals);

    /** 다시 처리해도 소용없어 사람이 확인해야 하는 이벤트의 청구 번호. */
    List<String> findClaimNosNeedingAttention(@Param("claimStatuses") List<ClaimStatus> claimStatuses,
                                              @Param("maxRevivals") int maxRevivals, @Param("limit") int limit);

    int countOverdue(@Param("overdueSeconds") long overdueSeconds);
}
