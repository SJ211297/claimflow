package com.claimflow.claim.infrastructure.persistence;

import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.claimflow.claim.domain.Policy;

@Mapper
public interface PolicyMapper {

    Optional<Policy> findById(@Param("policyId") Long policyId);

    List<Policy> findByCustomerId(@Param("customerId") Long customerId);
}
