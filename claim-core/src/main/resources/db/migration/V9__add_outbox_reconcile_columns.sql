-- 포기한 이유. EXHAUSTED(재시도를 다 씀)만 되살리고, REJECTED(요청이 잘못됨)는 사람이 확인한다.
ALTER TABLE outbox_event ADD (
    failure_type    VARCHAR2(20 CHAR),
    -- Reconcile 배치가 되살린 횟수. 끝없이 반복하지 않도록 제한한다.
    reconcile_count NUMBER(10) DEFAULT 0 NOT NULL
);

UPDATE outbox_event
SET failure_type = CASE WHEN last_error LIKE 'HospitalRejectedException%' THEN 'REJECTED' ELSE 'EXHAUSTED' END
WHERE status = 'FAILED';

-- 청구 하나에 같은 종류의 요청은 하나만 둔다. Reconcile 배치가 겹쳐 돌아도 요청이 두 번 만들어지지 않는다.
DROP INDEX idx_outbox_event_aggregate;
CREATE UNIQUE INDEX uq_outbox_event_aggregate ON outbox_event (aggregate_id, event_type);
