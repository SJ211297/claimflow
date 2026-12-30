package com.claimflow.claim.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.claimflow.claim.exception.ApprovedAmountExceededException;
import com.claimflow.claim.exception.InvalidClaimStatusTransitionException;

class ClaimTest {

    private static final BigDecimal COVERAGE = BigDecimal.valueOf(50_000_000);

    @Test
    void 청구를_접수하면_RECEIVED_상태로_시작한다() {
        Claim claim = Claim.receive("CL-TEST-000001", 1L, BigDecimal.valueOf(1_000_000));

        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.RECEIVED);
        assertThat(claim.getVersion()).isEqualTo(0L);
    }

    @Test
    void 청구_금액이_0이하이면_접수할_수_없다() {
        assertThatThrownBy(() -> Claim.receive("CL-TEST-000002", 1L, BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 서류_보완_요청_후_보완되면_심사중으로_전이한다() {
        Claim claim = Claim.receive("CL-TEST-000003", 1L, BigDecimal.valueOf(500_000));

        claim.requestDocuments("REVIEWER-1", "진단서 누락");
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.DOC_REQUESTED);

        claim.startReview("REVIEWER-1");
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.UNDER_REVIEW);
        assertThat(claim.getVersion()).isEqualTo(2L);
    }

    @Test
    void 서류가_처음부터_갖춰졌으면_RECEIVED에서_바로_심사중으로_전이한다() {
        Claim claim = Claim.receive("CL-TEST-000004", 1L, BigDecimal.valueOf(500_000));

        claim.startReview("REVIEWER-1");

        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.UNDER_REVIEW);
    }

    @Test
    void 심사중_상태에서_승인하면_승인금액이_반영된다() {
        Claim claim = Claim.receive("CL-TEST-000005", 1L, BigDecimal.valueOf(500_000));
        claim.startReview("REVIEWER-1");

        claim.approve("REVIEWER-1", BigDecimal.valueOf(450_000), COVERAGE);

        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.APPROVED);
        assertThat(claim.getApprovedAmount()).isEqualByComparingTo("450000");
    }

    @Test
    void 승인된_청구는_배치가_지급완료로_전이할_수_있다() {
        Claim claim = Claim.receive("CL-TEST-000006", 1L, BigDecimal.valueOf(500_000));
        claim.startReview("REVIEWER-1");
        claim.approve("REVIEWER-1", BigDecimal.valueOf(500_000), COVERAGE);

        claim.markAsPaid("BATCH", "배치 Job #1 지급 정산 완료");

        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.PAID);
    }

    @Test
    void 심사중_상태에서_부지급하려면_사유가_필수다() {
        Claim claim = Claim.receive("CL-TEST-000007", 1L, BigDecimal.valueOf(500_000));
        claim.startReview("REVIEWER-1");

        assertThatThrownBy(() -> claim.reject("REVIEWER-1", " "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 부지급된_청구는_다시_승인할_수_없다() {
        Claim claim = Claim.receive("CL-TEST-000008", 1L, BigDecimal.valueOf(500_000));
        claim.startReview("REVIEWER-1");
        claim.reject("REVIEWER-1", "약관상 보장 대상 아님");

        assertThatThrownBy(() -> claim.approve("REVIEWER-1", BigDecimal.valueOf(100_000), COVERAGE))
                .isInstanceOf(InvalidClaimStatusTransitionException.class);
    }

    @Test
    void 지급완료된_청구는_더_이상_전이할_수_없다() {
        Claim claim = Claim.receive("CL-TEST-000009", 1L, BigDecimal.valueOf(500_000));
        claim.startReview("REVIEWER-1");
        claim.approve("REVIEWER-1", BigDecimal.valueOf(500_000), COVERAGE);
        claim.markAsPaid("BATCH", "지급 완료");

        assertThatThrownBy(() -> claim.markAsPaid("BATCH", "다시 지급"))
                .isInstanceOf(InvalidClaimStatusTransitionException.class);
    }

    @Test
    void 심사중에_서류가_부족하면_보완을_요청할_수_있다() {
        Claim claim = underReview(500_000);

        claim.requestDocuments("REVIEWER-1", "진단서 누락");

        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.DOC_REQUESTED);
    }

    @Test
    void 승인된_청구에는_서류_보완을_요청할_수_없다() {
        Claim claim = underReview(500_000);
        claim.approve("REVIEWER-1", BigDecimal.valueOf(500_000), COVERAGE);

        assertThatThrownBy(() -> claim.requestDocuments("REVIEWER-1", "진단서 누락"))
                .isInstanceOf(InvalidClaimStatusTransitionException.class);
    }

    @Test
    void 청구_금액보다_많이_승인할_수_없고_상태도_그대로다() {
        Claim claim = underReview(500_000);

        assertThatThrownBy(() -> claim.approve("REVIEWER-1", BigDecimal.valueOf(500_001), COVERAGE))
                .isInstanceOf(ApprovedAmountExceededException.class);

        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.UNDER_REVIEW);
        assertThat(claim.getVersion()).isEqualTo(1L);
    }

    @Test
    void 청구_금액이_한도보다_크면_한도까지만_승인할_수_있다() {
        Claim claim = underReview(60_000_000);

        assertThatThrownBy(() -> claim.approve("REVIEWER-1", BigDecimal.valueOf(50_000_001), COVERAGE))
                .isInstanceOf(ApprovedAmountExceededException.class);

        claim.approve("REVIEWER-1", COVERAGE, COVERAGE);
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.APPROVED);
    }

    @Test
    void 영원으로는_승인할_수_없다() {
        Claim claim = underReview(500_000);

        assertThatThrownBy(() -> claim.approve("REVIEWER-1", BigDecimal.ZERO, COVERAGE))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 병원_서류는_심사중에도_받지만_심사가_끝나면_받지_않는다() {
        Claim claim = Claim.receive("CL-TEST-000011", 1L, BigDecimal.valueOf(500_000));
        assertThat(claim.receiveHospitalDocument(DocumentType.DIAGNOSIS)).isPresent();
        claim.requestDocuments("REVIEWER-1", "진단서 누락");
        assertThat(claim.receiveHospitalDocument(DocumentType.DIAGNOSIS)).isPresent();
        claim.startReview("REVIEWER-1");
        assertThat(claim.receiveHospitalDocument(DocumentType.DIAGNOSIS)).get()
                .extracting(ClaimDocument::source).isEqualTo(DocumentSource.HOSPITAL);

        claim.approve("REVIEWER-1", BigDecimal.valueOf(500_000), COVERAGE);
        assertThat(claim.receiveHospitalDocument(DocumentType.DIAGNOSIS)).isEmpty();
        claim.markAsPaid("BATCH", "지급 완료");
        assertThat(claim.receiveHospitalDocument(DocumentType.DIAGNOSIS)).isEmpty();

        Claim rejected = underReview(500_000);
        rejected.reject("REVIEWER-1", "약관상 보장 대상 아님");
        assertThat(rejected.receiveHospitalDocument(DocumentType.DIAGNOSIS)).isEmpty();
    }

    @Test
    void 고객은_접수와_보완_요청_상태에서만_서류를_낼_수_있다() {
        for (ClaimStatus status : ClaimStatus.values()) {
            Claim claim = Claim.reconstruct(1L, "CL-1", 1L, status, BigDecimal.TEN, null, 0L, null);
            boolean expected = status == ClaimStatus.RECEIVED || status == ClaimStatus.DOC_REQUESTED;

            assertThat(claim.acceptsCustomerDocument()).isEqualTo(expected);
        }
    }

    @Test
    void 다음_상태는_실제로_허용되는_전이와_같다() {
        Claim claim = underReview(500_000);
        assertThat(claim.nextStatuses())
                .containsExactly(ClaimStatus.DOC_REQUESTED, ClaimStatus.APPROVED, ClaimStatus.REJECTED);

        claim.reject("REVIEWER-1", "보장 제외");
        assertThat(claim.nextStatuses()).isEmpty();
    }

    private static Claim underReview(long claimAmount) {
        Claim claim = Claim.receive("CL-TEST-000010", 1L, BigDecimal.valueOf(claimAmount));
        claim.startReview("REVIEWER-1");
        return claim;
    }
}
