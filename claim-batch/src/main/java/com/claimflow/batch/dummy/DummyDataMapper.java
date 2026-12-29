package com.claimflow.batch.dummy;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DummyDataMapper {

    long maxClaimId();

    void insertApprovedClaims(@Param("receivedDate") String receivedDate, @Param("size") int size);

    void insertHistories(@Param("afterId") long afterId);

    void gatherStatistics();
}
