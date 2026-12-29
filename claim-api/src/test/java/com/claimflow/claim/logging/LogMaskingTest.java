package com.claimflow.claim.logging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** common의 로그 설정이 앱에 실제로 적용되는지 콘솔 출력으로 확인한다. DB는 필요 없다. */
@SpringBootTest(classes = LogMaskingTest.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ExtendWith(OutputCaptureExtension.class)
class LogMaskingTest {

    @Test
    void 메시지와_예외에_섞인_개인정보가_콘솔에_가려져_나온다(CapturedOutput output) {
        LoggerFactory.getLogger(LogMaskingTest.class).error("고객 전화 {}", "010-0000-0001",
                new IllegalStateException("저장 실패", new IllegalArgumentException("rrn=900229-1234567")));

        assertThat(output).contains("010-****-0001", "rrn=900229-1******", "LogMaskingTest")
                .doesNotContain("010-0000-0001", "900229-1234567");
    }
}
