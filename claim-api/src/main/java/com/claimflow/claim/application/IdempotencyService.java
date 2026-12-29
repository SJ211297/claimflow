package com.claimflow.claim.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.function.Supplier;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.claimflow.claim.exception.IdempotencyKeyReusedException;
import com.claimflow.claim.infrastructure.persistence.IdempotencyKeyMapper;
import com.claimflow.claim.infrastructure.persistence.IdempotencyRecord;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 같은 고객이 같은 키로 보낸 요청은 한 번만 실행하고, 이후에는 처음 결과를 그대로 돌려준다.
 */
@Service
public class IdempotencyService {

    private final IdempotencyKeyMapper idempotencyKeyMapper;
    private final ObjectMapper objectMapper;

    public IdempotencyService(IdempotencyKeyMapper idempotencyKeyMapper, ObjectMapper objectMapper) {
        this.idempotencyKeyMapper = idempotencyKeyMapper;
        this.objectMapper = objectMapper;
    }

    /**
     * 키 저장과 action을 한 트랜잭션으로 묶는다. action이 실패하면 키도 롤백되어 같은 키로 다시 시도할 수 있다.
     *
     * 같은 키가 동시에 오면 나중 요청의 INSERT가 유니크 제약에서 먼저 온 트랜잭션이 끝날 때까지 기다린다.
     * - 먼저 온 쪽이 커밋하면: 중복 오류가 나고, 저장된 결과를 읽어 돌려준다.
     * - 먼저 온 쪽이 롤백하면: INSERT가 성공해 나중 요청이 직접 처리한다.
     *
     * 중복 오류 뒤에 같은 트랜잭션에서 조회할 수 있는 이유: Oracle은 실패한 문장만 롤백한다.
     * (PostgreSQL은 트랜잭션 전체가 중단되므로 ON CONFLICT DO NOTHING을 써야 한다.)
     */
    @Transactional
    public <T> T execute(Long customerId, String key, String requestContent, Class<T> responseType,
                         Supplier<T> action) {
        String requestHash = sha256(requestContent);
        try {
            idempotencyKeyMapper.insert(customerId, key, requestHash);
        } catch (DuplicateKeyException e) {
            return replay(customerId, key, requestHash, responseType);
        }
        T response = action.get();
        idempotencyKeyMapper.saveResponse(customerId, key, toJson(response));
        return response;
    }

    private <T> T replay(Long customerId, String key, String requestHash, Class<T> responseType) {
        IdempotencyRecord saved = idempotencyKeyMapper.findByKey(customerId, key);
        if (!saved.requestHash().equals(requestHash)) {
            throw new IdempotencyKeyReusedException();
        }
        try {
            return objectMapper.readValue(saved.responseBody(), responseType);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("저장된 응답을 읽을 수 없습니다.", e);
        }
    }

    private String toJson(Object response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("응답을 저장할 수 없습니다.", e);
        }
    }

    private static String sha256(String content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
