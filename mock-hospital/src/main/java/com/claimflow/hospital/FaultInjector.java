package com.claimflow.hospital;

import java.util.concurrent.ThreadLocalRandom;

import org.springframework.stereotype.Component;

/** 설정한 확률로 장애를 일으킨다. */
@Component
public class FaultInjector {

    private final HospitalProperties properties;

    public FaultInjector(HospitalProperties properties) {
        this.properties = properties;
    }

    /** 요청을 처리하기 전에 부른다. 실패하면 병원에는 아무 기록도 남지 않는다. */
    public void maybeFail() {
        if (happens(properties.failureRate())) {
            throw new HospitalUnavailableException();
        }
    }

    /** 요청을 처리한 뒤에 부른다. 요청한 쪽은 타임아웃이 나도 병원에서는 이미 처리된 상태가 된다. */
    public void maybeDelay() {
        if (happens(properties.delayRate())) {
            try {
                Thread.sleep(properties.delay().toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    // nextDouble()은 0 이상 1 미만이라, 확률이 0이면 절대 일어나지 않고 1이면 항상 일어난다.
    private static boolean happens(double rate) {
        return ThreadLocalRandom.current().nextDouble() < rate;
    }
}
