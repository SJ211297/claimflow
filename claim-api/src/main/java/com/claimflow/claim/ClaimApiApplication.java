package com.claimflow.claim;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.claimflow.claim.infrastructure.persistence")
public class ClaimApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(ClaimApiApplication.class, args);
    }
}
