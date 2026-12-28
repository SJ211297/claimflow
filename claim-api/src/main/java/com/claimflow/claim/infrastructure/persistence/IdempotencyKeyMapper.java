package com.claimflow.claim.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface IdempotencyKeyMapper {

    void insert(@Param("key") String key, @Param("requestHash") String requestHash);

    void saveResponse(@Param("key") String key, @Param("responseBody") String responseBody);

    IdempotencyRecord findByKey(@Param("key") String key);
}
