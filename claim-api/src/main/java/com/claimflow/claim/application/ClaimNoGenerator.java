package com.claimflow.claim.application;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Component;

import com.claimflow.claim.infrastructure.persistence.ClaimMapper;

/**
 * "CL-20261224-000123" 형태의 사람이 읽을 수 있는 청구 번호를 만든다.
 * DB가 발급하는 내부 PK(id)와 분리해, 고객에게 PK를 그대로 노출하지 않기 위함이다.
 * 뒷자리는 날짜와 무관하게 계속 늘어나는 시퀀스라 서버가 여러 대여도 겹치지 않는다. 100만을 넘으면 7자리가 된다.
 * 번호를 추측할 수 있으므로, 인증을 도입하면 조회할 때 본인 청구인지 반드시 확인해야 한다.
 */
@Component
public class ClaimNoGenerator {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");
    // 서버 시간대가 UTC여도 접수일이 한국 날짜로 찍히게 한다.
    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private final ClaimMapper claimMapper;

    public ClaimNoGenerator(ClaimMapper claimMapper) {
        this.claimMapper = claimMapper;
    }

    public String next() {
        return next(LocalDate.now(ZONE));
    }

    public String next(LocalDate receivedDate) {
        return "CL-%s-%06d".formatted(receivedDate.format(DATE_FORMAT), claimMapper.nextClaimNoSequence());
    }
}
