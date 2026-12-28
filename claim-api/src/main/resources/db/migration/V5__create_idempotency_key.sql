-- 같은 청구 요청이 여러 번 와도 한 건만 만들기 위한 테이블.
-- response_body는 같은 트랜잭션에서 곧바로 채우므로, 다른 트랜잭션에는 항상 값이 있는 상태로 보인다.
CREATE TABLE idempotency_key (
    idem_key      VARCHAR2(100 CHAR) PRIMARY KEY,
    request_hash  CHAR(64)           NOT NULL,
    response_body CLOB,
    created_at    TIMESTAMP          DEFAULT SYSTIMESTAMP NOT NULL
);
