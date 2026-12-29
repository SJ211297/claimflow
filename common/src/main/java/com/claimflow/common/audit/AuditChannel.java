package com.claimflow.common.audit;

/** 어떤 경로로 들어온 요청인지. 요청 값을 믿지 않고 앱 설정으로 정한다. */
public enum AuditChannel {
    WEB, API, AI_AGENT
}
