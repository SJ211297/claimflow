package com.claimflow.claim.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ClaimStatusHistoryMapper {

    void insert(ClaimStatusHistoryEntity history);
}
