package com.claimflow.claim.infrastructure.persistence;

import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface CustomerMapper {

    Optional<CustomerRow> findByPolicyId(@Param("policyId") Long policyId);

    /** 주민번호가 비어 있을 때만 채운다. 여러 번 실행하거나 앱이 여러 대여도 결과가 같다. */
    int fillRrnIfAbsent(@Param("phone") String phone, @Param("rrnEncrypted") String rrnEncrypted);
}
