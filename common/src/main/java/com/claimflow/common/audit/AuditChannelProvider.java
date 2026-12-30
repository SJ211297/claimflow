package com.claimflow.common.audit;

/** 지금 요청이 들어온 경로. 요청에 적힌 값이 아니라 앱이 확인한 인증 방식으로 정해야 한다. */
public interface AuditChannelProvider {

    AuditChannel currentChannel();
}
