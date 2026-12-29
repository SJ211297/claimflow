package com.claimflow.common.audit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 서비스 메서드에 붙이면 성공과 실패가 모두 audit_log에 남는다. 대상은 {@link AuditTarget}으로 표시한다. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Audited {

    String action();
}
