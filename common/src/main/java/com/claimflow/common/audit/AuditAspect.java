package com.claimflow.common.audit;

import java.lang.reflect.Parameter;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;

/** @Audited 메서드를 감싸 결과를 기록한다. 서비스의 트랜잭션보다 바깥에 있어야 하므로 순서를 앞에 둔다. */
@Aspect
@Order(0)
public class AuditAspect {

    private static final Logger log = LoggerFactory.getLogger(AuditAspect.class);

    private final AuditTrail auditTrail;
    private final AuditActorProvider actorProvider;

    public AuditAspect(AuditTrail auditTrail, AuditActorProvider actorProvider) {
        this.auditTrail = auditTrail;
        this.actorProvider = actorProvider;
    }

    @Around("@annotation(audited)")
    public Object audit(ProceedingJoinPoint work, Audited audited) throws Throwable {
        String actor = actorProvider.currentActor();
        String target = targetOf(work);
        try {
            return auditTrail.proceedAndRecord(work, actor, audited.action(), target);
        } catch (Throwable failure) {
            recordFailure(actor, audited.action(), target, failure);
            throw failure;
        }
    }

    /** 이미 실패한 요청이다. 기록까지 실패해도 원래 오류를 그대로 돌려줘야 하므로 여기서 멈춘다. */
    private void recordFailure(String actor, String action, String target, Throwable failure) {
        try {
            auditTrail.record(actor, action, target, AuditResult.FAILURE,
                    failure.getClass().getSimpleName() + ": " + failure.getMessage());
        } catch (RuntimeException e) {
            log.error("감사 로그를 저장하지 못했습니다. actor={}, action={}, target={}", actor, action, target, e);
        }
    }

    private static String targetOf(ProceedingJoinPoint work) {
        Parameter[] parameters = ((MethodSignature) work.getSignature()).getMethod().getParameters();
        for (int i = 0; i < parameters.length; i++) {
            if (parameters[i].isAnnotationPresent(AuditTarget.class)) {
                return truncate(String.valueOf(work.getArgs()[i]));
            }
        }
        return null;
    }

    /** 대상은 요청 주소에서 온 값이라 길이를 믿을 수 없다. 컬럼보다 길면 잘라서 기록한다. */
    private static String truncate(String target) {
        return target.length() <= 100 ? target : target.substring(0, 100);
    }
}
