package com.claimflow.batch.settlement;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.JobParametersInvalidException;

class SettlementDateValidationTest {

    @Test
    void 올바른_정산일은_통과한다() {
        assertThatCode(() -> validate("2026-12-29")).doesNotThrowAnyException();
    }

    @Test
    void 정산일이_없거나_날짜가_아니면_거절한다() {
        assertThatThrownBy(() -> PaymentSettlementJobConfig.validateSettlementDate(new JobParameters()))
                .isInstanceOf(JobParametersInvalidException.class);
        assertThatThrownBy(() -> validate("2026-13-01")).isInstanceOf(JobParametersInvalidException.class);
        assertThatThrownBy(() -> validate("20261229")).isInstanceOf(JobParametersInvalidException.class);
    }

    private static void validate(String date) throws JobParametersInvalidException {
        PaymentSettlementJobConfig.validateSettlementDate(
                new JobParametersBuilder().addString(PaymentSettlementJobConfig.SETTLEMENT_DATE, date).toJobParameters());
    }
}
