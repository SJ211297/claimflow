package com.claimflow.claim.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimRepository;
import com.claimflow.claim.domain.Policy;
import com.claimflow.claim.exception.DailyClaimLimitExceededException;
import com.claimflow.claim.exception.PolicyNotActiveException;
import com.claimflow.claim.exception.PolicyNotFoundException;
import com.claimflow.claim.infrastructure.persistence.ClaimDocumentMapper;
import com.claimflow.claim.infrastructure.persistence.ClaimStatusHistoryMapper;
import com.claimflow.claim.infrastructure.persistence.CustomerRepository;
import com.claimflow.claim.infrastructure.persistence.PolicyMapper;
import com.claimflow.claim.outbox.HospitalDocumentOutbox;

class ClaimServiceTest {

    private static final long CUSTOMER_ID = 10L;

    private final ClaimRepository claimRepository = mock(ClaimRepository.class);
    private final ClaimStatusHistoryMapper historyMapper = mock(ClaimStatusHistoryMapper.class);
    private final PolicyMapper policyMapper = mock(PolicyMapper.class);
    private final ClaimNoGenerator claimNoGenerator = mock(ClaimNoGenerator.class);
    private final HospitalDocumentOutbox hospitalDocumentOutbox = mock(HospitalDocumentOutbox.class);
    private final ClaimService claimService = new ClaimService(claimRepository, historyMapper,
            mock(ClaimDocumentMapper.class), policyMapper, mock(CustomerRepository.class), claimNoGenerator, hospitalDocumentOutbox, 3);

    @Test
    void 접수하면_청구와_최초_이력과_진단서_요청을_저장한다() {
        when(policyMapper.findById(1L)).thenReturn(Optional.of(policy("ACTIVE")));
        when(claimNoGenerator.next()).thenReturn("CL-TEST-000001");

        Claim claim = claimService.createClaim(CUSTOMER_ID, 1L, BigDecimal.valueOf(500_000));

        assertThat(claim.getClaimNo()).isEqualTo("CL-TEST-000001");
        verify(claimRepository, times(1)).save(claim);
        verify(historyMapper, times(1)).insert(any());
        verify(hospitalDocumentOutbox, times(1)).requestDiagnosis(claim);
    }

    @Test
    void 하루_접수_건수를_넘으면_저장하지_않는다() {
        when(policyMapper.findById(1L)).thenReturn(Optional.of(policy("ACTIVE")));
        when(claimRepository.countByCustomerIdSince(eq(CUSTOMER_ID), any())).thenReturn(2, 3);

        claimService.createClaim(CUSTOMER_ID, 1L, BigDecimal.TEN);
        assertThatThrownBy(() -> claimService.createClaim(CUSTOMER_ID, 1L, BigDecimal.TEN))
                .isInstanceOf(DailyClaimLimitExceededException.class).hasMessageContaining("3건");

        verify(claimRepository, times(1)).save(any());
    }

    @Test
    void 없는_계약으로_접수하면_예외를_던지고_아무것도_저장하지_않는다() {
        when(policyMapper.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> claimService.createClaim(CUSTOMER_ID, 999L, BigDecimal.valueOf(500_000)))
                .isInstanceOf(PolicyNotFoundException.class);

        verify(claimRepository, never()).save(any());
        verify(historyMapper, never()).insert(any());
        verify(hospitalDocumentOutbox, never()).requestDiagnosis(any());
    }

    @Test
    void 해지된_계약으로_접수하면_예외를_던지고_아무것도_저장하지_않는다() {
        when(policyMapper.findById(1L)).thenReturn(Optional.of(policy("TERMINATED")));

        assertThatThrownBy(() -> claimService.createClaim(CUSTOMER_ID, 1L, BigDecimal.valueOf(500_000)))
                .isInstanceOf(PolicyNotActiveException.class);

        verify(claimRepository, never()).save(any());
        verify(historyMapper, never()).insert(any());
        verify(hospitalDocumentOutbox, never()).requestDiagnosis(any());
    }

    @Test
    void 남의_계약으로_접수하면_없는_계약과_똑같이_거절한다() {
        when(policyMapper.findById(1L)).thenReturn(Optional.of(policy("ACTIVE")));

        assertThatThrownBy(() -> claimService.createClaim(99L, 1L, BigDecimal.valueOf(500_000)))
                .isInstanceOf(PolicyNotFoundException.class);

        verify(claimRepository, never()).save(any());
    }

    private static Policy policy(String status) {
        return new Policy(1L, CUSTOMER_ID, "TEST-01", status, BigDecimal.valueOf(50_000_000));
    }
}
