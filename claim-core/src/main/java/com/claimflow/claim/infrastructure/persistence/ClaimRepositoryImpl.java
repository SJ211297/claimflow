package com.claimflow.claim.infrastructure.persistence;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimRepository;
import com.claimflow.claim.domain.ClaimStatus;
import com.claimflow.claim.outbox.OutboxEvent;

@Repository
public class ClaimRepositoryImpl implements ClaimRepository {

    private final ClaimMapper claimMapper;

    public ClaimRepositoryImpl(ClaimMapper claimMapper) {
        this.claimMapper = claimMapper;
    }

    @Override
    public void save(Claim claim) {
        ClaimEntity entity = toEntity(claim);
        claimMapper.insert(entity);
        claim.assignId(entity.getId());
    }

    @Override
    public Optional<Claim> findByClaimNo(String claimNo) {
        ClaimEntity entity = claimMapper.findByClaimNo(claimNo);
        if (entity == null) {
            return Optional.empty();
        }
        return Optional.of(toDomain(entity));
    }

    @Override
    public List<Claim> findByStatus(ClaimStatus status, long offset, int limit) {
        return claimMapper.findByStatus(status.name(), offset, limit).stream().map(this::toDomain).toList();
    }

    @Override
    public List<Claim> findByCustomerId(long customerId, long offset, int limit) {
        return claimMapper.findByCustomerId(customerId, offset, limit).stream().map(this::toDomain).toList();
    }

    @Override
    public int countByCustomerIdSince(long customerId, LocalDateTime since) {
        return claimMapper.countByCustomerIdSince(customerId, since);
    }

    @Override
    public List<Claim> findByStatusAfterId(ClaimStatus status, long afterId, int limit) {
        return claimMapper.findByStatusAfterId(status.name(), afterId, limit).stream().map(this::toDomain).toList();
    }

    @Override
    public List<Claim> findWithoutHospitalRequest(LocalDateTime createdBefore, int limit) {
        return claimMapper.findWithoutHospitalRequest(ClaimStatus.beforeDecision(), createdBefore,
                OutboxEvent.HOSPITAL_DOCUMENT_REQUESTED, limit).stream().map(this::toDomain).toList();
    }

    @Override
    public int updateStatus(Claim claim, long expectedVersion) {
        return claimMapper.updateStatus(toEntity(claim), expectedVersion);
    }

    private ClaimEntity toEntity(Claim claim) {
        ClaimEntity entity = new ClaimEntity();
        entity.setId(claim.getId());
        entity.setClaimNo(claim.getClaimNo());
        entity.setPolicyId(claim.getPolicyId());
        entity.setStatus(claim.getStatus().name());
        entity.setClaimAmount(claim.getClaimAmount());
        entity.setApprovedAmount(claim.getApprovedAmount());
        entity.setVersion(claim.getVersion());
        entity.setCreatedAt(claim.getCreatedAt());
        return entity;
    }

    private Claim toDomain(ClaimEntity entity) {
        return Claim.reconstruct(
                entity.getId(),
                entity.getClaimNo(),
                entity.getPolicyId(),
                ClaimStatus.valueOf(entity.getStatus()),
                entity.getClaimAmount(),
                entity.getApprovedAmount(),
                entity.getVersion(),
                entity.getCreatedAt()
        );
    }
}
