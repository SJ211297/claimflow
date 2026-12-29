package com.claimflow.common.masking;

import ch.qos.logback.classic.PatternLayout;
import ch.qos.logback.classic.spi.ILoggingEvent;

/** 메시지만이 아니라 완성된 로그 전체를 가린다. 예외 메시지와 스택 트레이스에도 개인정보가 섞일 수 있기 때문이다. */
public class MaskingPatternLayout extends PatternLayout {

    @Override
    public String doLayout(ILoggingEvent event) {
        return LogMasker.mask(super.doLayout(event));
    }
}
