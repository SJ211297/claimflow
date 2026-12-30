package com.claimflow.common.audit;

import java.time.LocalDateTime;

import org.aspectj.lang.ProceedingJoinPoint;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.claimflow.common.audit.persistence.AuditLogMapper;
import com.claimflow.common.masking.LogMasker;

/** 감사 로그를 저장한다. */
public class AuditTrail {

    private static final int MAX_DETAIL = 500;

    private final AuditLogMapper auditLogMapper;
    private final AuditChannelProvider channelProvider;

    public AuditTrail(AuditLogMapper auditLogMapper, AuditChannelProvider channelProvider) {
        this.auditLogMapper = auditLogMapper;
        this.channelProvider = channelProvider;
    }

    /**
     * 실제 작업과 성공 기록을 한 트랜잭션으로 묶는다. 안쪽 서비스의 @Transactional은 이 트랜잭션에 참여한다.
     * 기록에 실패하면 작업도 취소되므로 "승인은 됐는데 기록이 없는" 상태가 생기지 않는다.
     */
    @Transactional(rollbackFor = Throwable.class)
    public Object proceedAndRecord(ProceedingJoinPoint work, String actor, String action, String target)
            throws Throwable {
        Object result = work.proceed();
        insert(actor, action, target, AuditResult.SUCCESS, null);
        return result;
    }

    /** 작업의 트랜잭션은 이미 취소됐으므로, 기록이 함께 사라지지 않게 새 트랜잭션에 저장한다. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String actor, String action, String target, AuditResult result, String detail) {
        insert(actor, action, target, result, detail);
    }

    private void insert(String actor, String action, String target, AuditResult result, String detail) {
        auditLogMapper.insert(new AuditLog(
                null, actor, channelProvider.currentChannel(), action, target, result, maskAndTruncate(detail),
                LocalDateTime.now()));
    }

    private static String maskAndTruncate(String detail) {
        if (detail == null) {
            return null;
        }
        // 자르고 나서 가리면 잘린 주민번호를 알아보지 못하므로 먼저 가린다.
        String masked = LogMasker.mask(detail);
        return masked.length() <= MAX_DETAIL ? masked : masked.substring(0, MAX_DETAIL);
    }
}
