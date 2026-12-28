-- 보안 규칙: 실존 회사/상품명이 아닌, 직접 만든 더미 데이터만 사용한다.
INSERT INTO policy (product_code, coverage_amount, status)
VALUES ('HEALTH-STANDARD-01', 50000000, 'ACTIVE');

INSERT INTO policy (product_code, coverage_amount, status)
VALUES ('HEALTH-PREMIUM-01', 100000000, 'ACTIVE');
