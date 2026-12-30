package com.claimflow.claim.infrastructure.persistence;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.claimflow.claim.domain.ClaimStatus;

@Mapper
public interface ClaimMapper {

    long nextClaimNoSequence();

    void insert(ClaimEntity claim);

    ClaimEntity findByClaimNo(@Param("claimNo") String claimNo);

    List<ClaimEntity> findByStatus(@Param("status") String status, @Param("offset") long offset,
                                   @Param("limit") int limit);

    List<ClaimEntity> findByCustomerId(@Param("customerId") long customerId, @Param("offset") long offset,
                                       @Param("limit") int limit);

    int countByCustomerIdSince(@Param("customerId") long customerId, @Param("since") LocalDateTime since);

    List<ClaimEntity> findByStatusAfterId(@Param("status") String status, @Param("afterId") long afterId,
                                          @Param("limit") int limit);

    List<ClaimEntity> findWithoutHospitalRequest(@Param("statuses") List<ClaimStatus> statuses,
                                                 @Param("createdBefore") LocalDateTime createdBefore,
                                                 @Param("eventType") String eventType, @Param("limit") int limit);

    /**
     * status/approvedAmount/version을 갱신한다. WHERE id = ? AND version = expectedVersion 조건 때문에
     * 다른 트랜잭션이 먼저 갱신했으면 0건이 반환된다 (낙관적 락 충돌).
     */
    int updateStatus(@Param("claim") ClaimEntity claim, @Param("expectedVersion") long expectedVersion);
}
