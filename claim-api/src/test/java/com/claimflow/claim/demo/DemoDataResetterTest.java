package com.claimflow.claim.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Comparator;

import org.junit.jupiter.api.Test;

import com.claimflow.claim.demo.DemoClaimWriter.Plan;
import com.claimflow.claim.domain.ClaimStatus;

class DemoDataResetterTest {

    private final DemoDataMapper mapper = mock(DemoDataMapper.class);
    private final DemoClaimWriter writer = mock(DemoClaimWriter.class);
    private final DemoDataResetter resetter = new DemoDataResetter(mapper, writer, "CLAIMFLOW_DEMO");

    @Test
    void 데모용_계정이_아니면_아무것도_지우지_않는다() {
        for (String user : new String[] {"CLAIMFLOW", "ADMIN", "CLAIMFLOW_DEMO2", null}) {
            when(mapper.currentDatabaseUser()).thenReturn(user);
            assertThatThrownBy(resetter::reset).isInstanceOf(IllegalStateException.class).hasMessageContaining("CLAIMFLOW_DEMO");
        }

        verify(mapper, times(4)).currentDatabaseUser();
        verifyNoMoreInteractions(mapper);
        verifyNoInteractions(writer);
    }

    @Test
    void 데모용_계정이면_잠근_뒤_지우고_다시_채운다() {
        when(mapper.currentDatabaseUser()).thenReturn("CLAIMFLOW_DEMO");

        resetter.reset();

        var order = inOrder(mapper, writer);
        order.verify(mapper).lockAllClaims();
        order.verify(mapper).deletePayments();
        order.verify(mapper).deleteClaims();
        order.verify(writer).writeAll(any());
    }

    @Test
    void 공개_비밀번호가_없거나_관리자와_같으면_시작하지_않는다() {
        DemoConfig config = new DemoConfig();

        assertThatThrownBy(() -> config.demoAccounts("customer1", "reviewer1", "", "private")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> config.demoAccounts("customer1", "reviewer1", "same", "same")).isInstanceOf(IllegalStateException.class);
        assertThat(config.demoAccounts("customer1", "reviewer1", "public", "private").items())
                .extracting(DemoAccount::password).containsExactly("public", "public");
    }

    @Test
    void 처리된_청구는_이력이_미래가_되지_않을_만큼_오래됐다() {
        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 0, 5);

        assertThat(DemoClaimWriter.plans(now))
                .isSortedAccordingTo(Comparator.comparing(Plan::createdAt))
                .allSatisfy(plan -> assertThat(plan.createdAt())
                        .isBefore(plan.status() == ClaimStatus.RECEIVED ? now : now.minusDays(1)));
    }
}
