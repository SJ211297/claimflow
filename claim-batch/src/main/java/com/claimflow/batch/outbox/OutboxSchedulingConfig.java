package com.claimflow.batch.outbox;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** worker 프로필에서만 주기적으로 실행한다. 통합 테스트는 이 설정을 끄고 poll()을 직접 부른다. */
@Configuration
@Profile("worker")
@ConditionalOnProperty(name = "outbox.scheduling-enabled", matchIfMissing = true)
@EnableScheduling
class OutboxSchedulingConfig {

    private final OutboxWorker worker;

    OutboxSchedulingConfig(OutboxWorker worker) {
        this.worker = worker;
    }

    // fixedDelay는 앞의 실행이 끝난 뒤부터 센다. 병원이 느려도 실행이 겹쳐 쌓이지 않는다.
    @Scheduled(fixedDelayString = "${outbox.poll-interval}")
    void poll() {
        worker.poll();
    }
}
