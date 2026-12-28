package com.claimflow.claim.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimRepository;
import com.claimflow.claim.domain.Policy;
import com.claimflow.claim.exception.PolicyNotActiveException;
import com.claimflow.claim.exception.PolicyNotFoundException;
import com.claimflow.claim.infrastructure.persistence.ClaimStatusHistoryMapper;
import com.claimflow.claim.infrastructure.persistence.PolicyMapper;

class ClaimServiceTest {

    private final ClaimRepository claimRepository = mock(ClaimRepository.class);
    private final ClaimStatusHistoryMapper historyMapper = mock(ClaimStatusHistoryMapper.class);
    private final PolicyMapper policyMapper = mock(PolicyMapper.class);
    private final ClaimNoGenerator claimNoGenerator = mock(ClaimNoGenerator.class);
    private final ClaimService claimService =
            new ClaimService(claimRepository, historyMapper, policyMapper, claimNoGenerator);

    @Test
    void 청구번호가_중복되면_새_번호로_다시_저장하고_이력은_한_번만_남긴다() {
        when(policyMapper.findById(1L)).thenReturn(Optional.of(policy("ACTIVE")));
        when(claimNoGenerator.next()).thenReturn("CL-TEST-000001", "CL-TEST-000002");
        doThrow(new DuplicateKeyException("중복")).doNothing().when(claimRepository).save(any());

        Claim claim = claimService.createClaim(1L, BigDecimal.valueOf(500_000));

        assertThat(claim.getClaimNo()).isEqualTo("CL-TEST-000002");
        verify(historyMapper, times(1)).insert(any());
    }

    @Test
    void 청구번호가_계속_중복되면_세_번_시도한_뒤_예외를_던진다() {
        when(policyMapper.findById(1L)).thenReturn(Optional.of(policy("ACTIVE")));
        when(claimNoGenerator.next()).thenReturn("CL-TEST-000001");
        doThrow(new DuplicateKeyException("중복")).when(claimRepository).save(any());

        assertThatThrownBy(() -> claimService.createClaim(1L, BigDecimal.valueOf(500_000)))
                .isInstanceOf(DuplicateKeyException.class);

        verify(claimRepository, times(3)).save(any());
        verify(historyMapper, never()).insert(any());
    }

    @Test
    void 없는_계약으로_접수하면_예외를_던지고_아무것도_저장하지_않는다() {
        when(policyMapper.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> claimService.createClaim(999L, BigDecimal.valueOf(500_000)))
                .isInstanceOf(PolicyNotFoundException.class);

        verify(claimRepository, never()).save(any());
        verify(historyMapper, never()).insert(any());
    }

    @Test
    void 해지된_계약으로_접수하면_예외를_던지고_아무것도_저장하지_않는다() {
        when(policyMapper.findById(1L)).thenReturn(Optional.of(policy("TERMINATED")));

        assertThatThrownBy(() -> claimService.createClaim(1L, BigDecimal.valueOf(500_000)))
                .isInstanceOf(PolicyNotActiveException.class);

        verify(claimRepository, never()).save(any());
        verify(historyMapper, never()).insert(any());
    }

    private static Policy policy(String status) {
        return new Policy(1L, status, BigDecimal.valueOf(50_000_000));
    }
}
