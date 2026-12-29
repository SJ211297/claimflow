package com.claimflow.batch.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimRepository;
import com.claimflow.claim.domain.ClaimStatus;

class ApprovedClaimReaderTest {

    private final ClaimRepository claimRepository = mock(ClaimRepository.class);
    private final ApprovedClaimReader reader = new ApprovedClaimReader(claimRepository, 2);

    @Test
    void 마지막으로_읽은_id_다음부터_이어_읽고_끝나면_null을_돌려준다() {
        when(claimRepository.findByStatusAfterId(ClaimStatus.APPROVED, 0, 2)).thenReturn(List.of(approved(3), approved(7)));
        when(claimRepository.findByStatusAfterId(ClaimStatus.APPROVED, 7, 2)).thenReturn(List.of(approved(8)));
        when(claimRepository.findByStatusAfterId(ClaimStatus.APPROVED, 8, 2)).thenReturn(List.of());

        assertThat(reader.read().getId()).isEqualTo(3);
        assertThat(reader.read().getId()).isEqualTo(7);
        assertThat(reader.read().getId()).isEqualTo(8);
        assertThat(reader.read()).isNull();
    }

    @Test
    void 대상이_없으면_바로_null을_돌려준다() {
        when(claimRepository.findByStatusAfterId(ClaimStatus.APPROVED, 0, 2)).thenReturn(List.of());

        assertThat(reader.read()).isNull();
    }

    private static Claim approved(long id) {
        return Claim.reconstruct(id, "CL-TEST-" + id, 1L, ClaimStatus.APPROVED,
                BigDecimal.valueOf(500_000), BigDecimal.valueOf(450_000), 2, LocalDateTime.now());
    }
}
