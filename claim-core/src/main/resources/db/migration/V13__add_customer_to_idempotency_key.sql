-- 멱등성 키를 고객별로 구분한다. 다른 고객이 우연히 같은 키를 보내도 남의 응답을 받지 않는다.
ALTER TABLE idempotency_key ADD (customer_id NUMBER(19) REFERENCES customer (id));

-- 저장된 응답의 계약 번호로 어느 고객의 요청이었는지 찾는다.
UPDATE idempotency_key k
SET customer_id = (
    SELECT p.customer_id FROM policy p
    WHERE p.id = JSON_VALUE(k.response_body, '$.policyId' RETURNING NUMBER)
);
-- 주인을 알 수 없는 키는 다시 쓸 수 없으므로 지운다. 청구 자체는 그대로 남는다.
DELETE FROM idempotency_key WHERE customer_id IS NULL;

ALTER TABLE idempotency_key DROP PRIMARY KEY;
ALTER TABLE idempotency_key ADD CONSTRAINT pk_idempotency_key PRIMARY KEY (customer_id, idem_key);
