package com.claimflow.claim.infrastructure.persistence;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.claimflow.claim.domain.ClaimTransition;

@Mapper
public interface ClaimStatusHistoryMapper {

    void insert(ClaimStatusHistoryEntity history);

    List<ClaimTransition> findByClaimId(@Param("claimId") Long claimId);
}
