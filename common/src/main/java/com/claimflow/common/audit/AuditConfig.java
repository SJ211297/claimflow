package com.claimflow.common.audit;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.claimflow.common.audit.persistence.AuditLogMapper;

/** 감사 로그가 필요한 앱이 @Import로 가져다 쓴다. AuditActorProvider와 audit.channel은 앱이 정한다. */
@Configuration
@MapperScan("com.claimflow.common.audit.persistence")
public class AuditConfig {

    @Bean
    AuditTrail auditTrail(AuditLogMapper auditLogMapper, @Value("${audit.channel}") AuditChannel channel) {
        return new AuditTrail(auditLogMapper, channel);
    }

    @Bean
    AuditAspect auditAspect(AuditTrail auditTrail, AuditActorProvider actorProvider) {
        return new AuditAspect(auditTrail, actorProvider);
    }
}
