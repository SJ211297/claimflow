package com.claimflow.batch;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.oracle.OracleContainer;

/** 로컬 .env에 Oracle Cloud 주소가 있어도 @ServiceConnection이 접속 정보를 임시 컨테이너 값으로 덮어쓴다. */
@TestConfiguration(proxyBeanMethods = false)
public class OracleTestConfig {

    @Bean
    @ServiceConnection
    OracleContainer oracle() {
        return new OracleContainer("gvenzl/oracle-free:23.26.4-slim");
    }
}
