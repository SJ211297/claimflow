package com.claimflow.common.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import com.claimflow.common.audit.persistence.AuditLogMapper;

class AuditAspectTest {

    private final AuditLogMapper mapper = mock(AuditLogMapper.class);
    private final Sample sample = audited(new Sample());

    @Test
    void 성공하면_누가_무엇에_무엇을_했는지_남긴다() {
        assertThat(sample.approve("메모", "CL-1")).isEqualTo("ok");

        AuditLog saved = saved();
        assertThat(saved.actor()).isEqualTo("reviewer1");
        assertThat(saved.channel()).isEqualTo(AuditChannel.WEB);
        assertThat(saved.action()).isEqualTo("APPROVE");
        assertThat(saved.target()).isEqualTo("CL-1");
        assertThat(saved.result()).isEqualTo(AuditResult.SUCCESS);
    }

    @Test
    void 실패하면_가린_이유를_남기고_원래_예외를_그대로_던진다() {
        assertThatThrownBy(() -> sample.fail("CL-2")).isInstanceOf(IllegalStateException.class);

        AuditLog saved = saved();
        assertThat(saved.result()).isEqualTo(AuditResult.FAILURE);
        assertThat(saved.maskedDetail()).startsWith("IllegalStateException: 900230-1******").hasSizeLessThanOrEqualTo(500);
    }

    @Test
    void 실패_기록까지_실패해도_원래_예외를_던진다() {
        doThrow(new IllegalArgumentException("DB 오류")).when(mapper).insert(any());

        assertThatThrownBy(() -> sample.fail("CL-3")).isInstanceOf(IllegalStateException.class);
    }

    private AuditLog saved() {
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(mapper).insert(captor.capture());
        return captor.getValue();
    }

    private Sample audited(Sample target) {
        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        factory.addAspect(new AuditAspect(new AuditTrail(mapper, () -> AuditChannel.WEB), () -> "reviewer1"));
        return factory.getProxy();
    }

    static class Sample {

        @Audited(action = "APPROVE")
        String approve(String memo, @AuditTarget String claimNo) {
            return "ok";
        }

        @Audited(action = "APPROVE")
        void fail(@AuditTarget String claimNo) {
            throw new IllegalStateException("900230-1234567 " + "가".repeat(600));
        }
    }
}
