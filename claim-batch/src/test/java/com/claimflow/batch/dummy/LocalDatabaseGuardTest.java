package com.claimflow.batch.dummy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.JobParametersInvalidException;

class LocalDatabaseGuardTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "jdbc:oracle:thin:@//localhost:1521/FREEPDB1",
            "jdbc:oracle:thin:@localhost:32768/freepdb1",
            "jdbc:oracle:thin:@//127.0.0.1:1521/FREEPDB1"})
    void 로컬_DB는_허용한다(String url) {
        assertThat(LocalDatabaseGuard.isLocal(url)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "jdbc:oracle:thin:@mydb_low?TNS_ADMIN=C:/wallet",
            "jdbc:oracle:thin:@//db.example.com:1521/FREEPDB1",
            "jdbc:oracle:thin:@//localhost.example.com:1521/FREEPDB1",
            "jdbc:oracle:thin:@mydb_low?TNS_ADMIN=//localhost/wallet"})
    void 로컬이_아니면_거절한다(String url) {
        assertThat(LocalDatabaseGuard.isLocal(url)).isFalse();
    }

    @Test
    void 건수가_없거나_범위를_벗어나면_거절한다() {
        assertThatCode(() -> validate("500000")).doesNotThrowAnyException();
        assertThatThrownBy(() -> DummyDataJobConfig.validateCount(new JobParameters()))
                .isInstanceOf(JobParametersInvalidException.class);
        for (String invalid : new String[] {"0", "-1", "1000001", "많이"}) {
            assertThatThrownBy(() -> validate(invalid)).isInstanceOf(JobParametersInvalidException.class);
        }
    }

    private static void validate(String count) throws JobParametersInvalidException {
        DummyDataJobConfig.validateCount(
                new JobParametersBuilder().addString(DummyDataJobConfig.COUNT, count).toJobParameters());
    }
}
