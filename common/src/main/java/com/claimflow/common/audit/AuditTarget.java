package com.claimflow.common.audit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 무엇에 대한 행위인지 알려 주는 파라미터(예: 청구 번호). 개인정보가 든 값에는 붙이지 않는다. */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuditTarget {
}
