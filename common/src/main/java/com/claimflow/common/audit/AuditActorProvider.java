package com.claimflow.common.audit;

/** 지금 요청한 사람. 로그인 방식은 앱마다 다르므로 각 앱이 구현한다. */
public interface AuditActorProvider {

    String currentActor();
}
