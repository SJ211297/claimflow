package com.claimflow.claim.domain;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 도메인이 바라보는 영속성 포트. MyBatis 구현 세부사항이 도메인으로 새지 않도록 분리한다.
 */
public interface ClaimRepository {

    void save(Claim claim);

    Optional<Claim> findByClaimNo(String claimNo);

    /** 해당 상태의 청구를 먼저 접수된 순서로 조회한다. */
    List<Claim> findByStatus(ClaimStatus status, long offset, int limit);

    /** 고객이 가진 모든 계약의 청구를 최근에 접수된 것부터 조회한다. */
    List<Claim> findByCustomerId(long customerId, long offset, int limit);

    int countByCustomerIdSince(long customerId, LocalDateTime since);

    /** 해당 상태의 청구 중 id가 afterId보다 큰 것을 id 순으로 조회한다. 전체를 훑는 배치용 키셋 조회. */
    List<Claim> findByStatusAfterId(ClaimStatus status, long afterId, int limit);

    /** createdBefore 이전에 접수됐고 심사가 끝나지 않았는데, 병원 서류도 없고 요청한 기록도 없는 청구를 조회한다. */
    List<Claim> findWithoutHospitalRequest(LocalDateTime createdBefore, int limit);

    /**
     * 상태 변경을 낙관적 락으로 반영한다.
     * WHERE id = ? AND version = expectedVersion 조건이 걸리므로,
     * 다른 트랜잭션이 먼저 갱신했다면 영향받은 row가 0건이 된다.
     *
     * @param claim          새 상태가 반영된 애그리게잇 (claim.getVersion()이 새 버전)
     * @param expectedVersion 전이 전에 읽었던 버전 (DB의 현재 버전과 일치해야 UPDATE 성공)
     * @return 변경된 row 수 (0이면 낙관적 락 충돌)
     */
    int updateStatus(Claim claim, long expectedVersion);
}
