package com.claimflow.claim.application;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Component;

/**
 * "CL-20261224-000123" 형태의 사람이 읽을 수 있는 청구 번호를 만든다.
 * DB가 발급하는 내부 PK(id)와 분리해, 고객에게 PK를 그대로 노출하지 않기 위함이다.
 * 충돌 가능성이 0은 아니므로 UNIQUE 제약 + 삽입 실패 시 재시도로 유일성을 보장한다 (ClaimService 참고).
 */
@Component
public class ClaimNoGenerator {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final SecureRandom RANDOM = new SecureRandom();

    public String next() {
        String date = LocalDate.now().format(DATE_FORMAT);
        int suffix = RANDOM.nextInt(1_000_000);
        return "CL-%s-%06d".formatted(date, suffix);
    }
}
