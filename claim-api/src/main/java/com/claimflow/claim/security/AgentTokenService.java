package com.claimflow.claim.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.claimflow.claim.exception.AgentTokenNotFoundException;
import com.claimflow.claim.exception.TooManyAgentTokensException;
import com.claimflow.claim.infrastructure.persistence.AgentToken;
import com.claimflow.claim.infrastructure.persistence.AgentTokenMapper;
import com.claimflow.claim.infrastructure.persistence.AgentTokenOwner;
import com.claimflow.common.audit.AuditTarget;
import com.claimflow.common.audit.Audited;

/** AI 비서용 조회 전용 토큰을 만들고 확인한다. */
@Service
public class AgentTokenService {

    // 토큰이 실수로 공개됐을 때 알아보고 찾을 수 있게 붙인다.
    private static final String PREFIX = "cfa_";
    private static final int RANDOM_BYTES = 32;

    private final AgentTokenMapper mapper;
    private final int maxActive;
    private final Duration validity;
    private final SecureRandom random = new SecureRandom();

    public AgentTokenService(AgentTokenMapper mapper,
                             @Value("${agent-token.max-active}") int maxActive,
                             @Value("${agent-token.validity}") Duration validity) {
        this.mapper = mapper;
        this.maxActive = maxActive;
        this.validity = validity;
    }

    /** 원본 토큰은 이 응답에만 담긴다. 잃어버리면 다시 볼 수 없고 새로 발급해야 한다. */
    @Audited(action = "ISSUE_AGENT_TOKEN")
    @Transactional
    public IssuedToken issue(String username, String name) {
        LocalDateTime now = LocalDateTime.now();
        // 동시에 발급하면 한두 개 넘을 수 있다. 끝없이 쌓이는 것만 막으면 되므로 잠그지 않는다.
        if (mapper.findUsable(username, now).size() >= maxActive) {
            throw new TooManyAgentTokensException(maxActive);
        }
        byte[] bytes = new byte[RANDOM_BYTES];
        random.nextBytes(bytes);
        String token = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        LocalDateTime expiresAt = now.plus(validity);
        mapper.insert(username, name, hash(token), now, expiresAt);
        return new IssuedToken(token, expiresAt);
    }

    @Transactional(readOnly = true)
    public List<AgentToken> findUsable(String username) {
        return mapper.findUsable(username, LocalDateTime.now());
    }

    /** 남의 토큰도 없는 토큰으로 답한다. */
    @Audited(action = "REVOKE_AGENT_TOKEN")
    @Transactional
    public void revoke(String username, @AuditTarget long id) {
        if (mapper.revoke(username, id, LocalDateTime.now()) == 0) {
            throw new AgentTokenNotFoundException();
        }
    }

    /** 요청마다 DB에서 확인하므로 폐기하면 바로 막힌다. */
    @Transactional
    public Optional<AgentTokenOwner> authenticate(String token) {
        LocalDateTime now = LocalDateTime.now();
        Optional<AgentTokenOwner> owner = mapper.findUsableOwner(hash(token), now);
        // 마지막 사용 시각은 분 단위면 충분하다. 요청마다 쓰지 않아 DB 부담을 줄인다.
        owner.ifPresent(found -> mapper.touch(found.tokenId(), now, now.minusMinutes(1)));
        return owner;
    }

    /**
     * 비밀번호와 달리 느린 BCrypt를 쓰지 않는다. 토큰은 256비트 무작위 값이라 해시를 알아도 대입해서 찾을 수 없고,
     * 같은 토큰은 항상 같은 해시가 되어야 DB에서 바로 찾을 수 있다.
     */
    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public record IssuedToken(String token, LocalDateTime expiresAt) {

        /** 로그에 원본 토큰이 찍히지 않게 한다. */
        @Override
        public String toString() {
            return "IssuedToken[expiresAt=" + expiresAt + "]";
        }
    }
}
