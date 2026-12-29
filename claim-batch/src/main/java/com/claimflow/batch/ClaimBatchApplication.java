package com.claimflow.batch;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Profiles;

@SpringBootApplication(scanBasePackages = {"com.claimflow.batch", "com.claimflow.claim"})
@ConfigurationPropertiesScan
@MapperScan({"com.claimflow.claim.infrastructure.persistence", "com.claimflow.batch.settlement",
        "com.claimflow.batch.dummy"})
public class ClaimBatchApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(ClaimBatchApplication.class, args);
        // worker 프로필은 계속 켜져서 Outbox를 처리하고, 그 외에는 Job 하나를 실행하고 끝낸다.
        if (context.getEnvironment().acceptsProfiles(Profiles.of("worker"))) {
            return;
        }
        // Job이 실패하면 프로세스도 0이 아닌 값으로 끝나야 스케줄러가 실패를 알 수 있다.
        System.exit(SpringApplication.exit(context));
    }
}
