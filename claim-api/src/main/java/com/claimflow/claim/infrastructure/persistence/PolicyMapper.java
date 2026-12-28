package com.claimflow.claim.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface PolicyMapper {

    int countById(@Param("policyId") Long policyId);
}
