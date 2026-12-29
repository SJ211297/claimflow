package com.claimflow.common.masking;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LogMaskerTest {

    @Test
    void 문장_속_주민번호와_전화번호를_모두_가린다() {
        assertThat(LogMasker.mask("rrn=900229-1234567, {\"rrn\":\"9002292345678\"} 연락처 010-0000-0001/01000000002"))
                .isEqualTo("rrn=900229-1******, {\"rrn\":\"900229-2******\"} 연락처 010-****-0001/010-****-0002");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "청구 CL-20261229-000101 완료",
            "traceId=8f3c2a10-1234-4567-8901-123456789012",
            "2026-12-29T16:01:23.743+09:00 금액 50000000",
    })
    void 청구번호와_시각과_금액은_건드리지_않는다(String line) {
        assertThat(LogMasker.mask(line)).isEqualTo(line);
    }
}
