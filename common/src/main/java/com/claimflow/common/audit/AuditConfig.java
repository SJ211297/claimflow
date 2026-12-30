package com.claimflow.common.audit;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.claimflow.common.audit.persistence.AuditLogMapper;

/** 감사 로그가 필요한 앱이 @Import로 가져다 쓴다. AuditActorProvider와 AuditChannelProvider는 앱이 구현한다. */
@Configuration
@MapperScan("com.claimflow.common.audit.persistence")
public class AuditConfig {

    @Bean
    AuditTrail auditTrail(AuditLogMapper auditLogMapper, AuditChannelProvider channelProvider) {
        return new AuditTrail(auditLogMapper, channelProvider);
    }

    @Bean
    AuditAspect auditAspect(AuditTrail auditTrail, AuditActorProvider actorProvider) {
        return new AuditAspect(auditTrail, actorProvider);
    }
}
