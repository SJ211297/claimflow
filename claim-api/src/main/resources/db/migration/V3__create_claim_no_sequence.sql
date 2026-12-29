-- 청구 번호 발급용. 난수 방식은 하루 약 1,200건만 돼도 충돌 확률이 50%에 이르러 시퀀스로 바꾼다.
-- 롤백되거나 캐시가 비워지면 번호가 건너뛸 수 있다. 유일하면 되므로 빈 번호는 문제가 되지 않는다.
CREATE SEQUENCE claim_no_seq START WITH 1 INCREMENT BY 1 CACHE 100;
