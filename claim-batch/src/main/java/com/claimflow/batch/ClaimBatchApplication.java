package com.claimflow.batch;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {"com.claimflow.batch", "com.claimflow.claim"})
@MapperScan({"com.claimflow.claim.infrastructure.persistence", "com.claimflow.batch.settlement",
        "com.claimflow.batch.dummy"})
public class ClaimBatchApplication {

    public static void main(String[] args) {
        // Job이 실패하면 프로세스도 0이 아닌 값으로 끝나야 스케줄러가 실패를 알 수 있다.
        System.exit(SpringApplication.exit(SpringApplication.run(ClaimBatchApplication.class, args)));
    }
}
