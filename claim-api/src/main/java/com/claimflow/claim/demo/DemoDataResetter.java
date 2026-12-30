package com.claimflow.claim.demo;

import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 청구 데이터와 AI 비서용 토큰을 모두 지우고 처음 상태로 되돌린다.
 * 한 트랜잭션이라 도중에 접속한 사람에게는 지우기 전이나 새로 채운 뒤의 데이터만 보인다.
 * 감사 로그는 고치거나 지우지 않는다는 원칙에 따라 남겨 둔다.
 */
@Service
@Profile("demo")
class DemoDataResetter {

    private final DemoDataMapper mapper;
    private final DemoClaimWriter claimWriter;
    private final String demoDatabaseUser;

    DemoDataResetter(DemoDataMapper mapper, DemoClaimWriter claimWriter,
                     @Value("${demo.database-user}") String demoDatabaseUser) {
        this.mapper = mapper;
        this.claimWriter = claimWriter;
        this.demoDatabaseUser = demoDatabaseUser;
    }

    @Transactional
    public void reset() {
        requireDemoDatabase();
        mapper.lockAllClaims();
        mapper.deletePayments();
        mapper.deleteDocuments();
        mapper.deleteHistories();
        mapper.deleteIdempotencyKeys();
        mapper.deleteOutboxEvents();
        mapper.deleteAgentTokens();
        mapper.deleteClaims();
        claimWriter.writeAll(LocalDateTime.now());
    }

    /**
     * 프로필은 실수로 켤 수 있으므로, 지우기 직전에 실제로 접속한 DB 계정을 확인한다.
     * Oracle은 계정마다 테이블이 따로 있어, 계정이 다르면 개발용 데이터에는 닿지 않는다.
     */
    private void requireDemoDatabase() {
        String actual = mapper.currentDatabaseUser();
        if (!demoDatabaseUser.equalsIgnoreCase(actual)) {
            throw new IllegalStateException(
                    "데모 데이터는 %s 계정에서만 초기화할 수 있습니다. 지금 접속한 계정: %s".formatted(demoDatabaseUser, actual));
        }
    }
}
