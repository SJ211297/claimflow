package com.claimflow.claim.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.claimflow.claim.security.AgentAuthentication;
import com.claimflow.common.audit.AuditActorProvider;
import com.claimflow.common.audit.AuditChannel;
import com.claimflow.common.audit.AuditChannelProvider;
import com.claimflow.common.audit.AuditConfig;

@Configuration
@Import(AuditConfig.class)
public class ClaimAuditConfig {

    /** 요청에 적힌 이름이 아니라 로그인한 계정을 기록한다. */
    @Bean
    AuditActorProvider auditActorProvider() {
        return () -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            return authentication == null ? "anonymous" : authentication.getName();
        };
    }

    /** 토큰으로 들어왔는지는 필터가 확인한 결과로 판단한다. 요청이 스스로 밝힌 값은 쓰지 않는다. */
    @Bean
    AuditChannelProvider auditChannelProvider() {
        return () -> SecurityContextHolder.getContext().getAuthentication() instanceof AgentAuthentication
                ? AuditChannel.AI_AGENT : AuditChannel.WEB;
    }
}
