package com.claimflow.claim.security;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;

/**
 * AI가 같은 조회를 끝없이 반복해도 서버가 버티도록 토큰마다 1분 동안의 호출 횟수를 제한한다.
 * MCP 서버를 거치지 않고 토큰으로 API를 직접 불러도 적용되도록 여기서 센다.
 */
@Component
public class AgentCallLimiter {

    static final Duration WINDOW = Duration.ofMinutes(1);

    private final int maxCalls;
    private final Cache<Long, AtomicInteger> calls;

    @Autowired
    public AgentCallLimiter(@Value("${agent-token.calls-per-minute}") int maxCalls) {
        this(maxCalls, Ticker.systemTicker());
    }

    AgentCallLimiter(int maxCalls, Ticker ticker) {
        this.maxCalls = maxCalls;
        this.calls = Caffeine.newBuilder().expireAfterWrite(WINDOW).maximumSize(10_000).ticker(ticker).build();
    }

    boolean tryCall(long tokenId) {
        return calls.get(tokenId, id -> new AtomicInteger()).incrementAndGet() <= maxCalls;
    }
}
