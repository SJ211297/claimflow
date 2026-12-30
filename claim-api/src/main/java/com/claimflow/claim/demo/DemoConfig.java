package com.claimflow.claim.demo;

import java.util.List;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.claimflow.claim.security.UserRole;

/** 누구나 써 볼 수 있게 공개하는 서버에서만 켠다. 데이터를 지우는 매퍼도 이 프로필이 아니면 만들어지지 않는다. */
@Configuration
@Profile("demo")
@EnableScheduling
@MapperScan("com.claimflow.claim.demo")
class DemoConfig {

    @Bean
    DemoAccounts demoAccounts(@Value("${demo.public-customer}") String customer,
                              @Value("${demo.public-reviewer}") String reviewer,
                              @Value("${demo.public-password}") String publicPassword,
                              @Value("${demo.user-password}") String privatePassword) {
        if (publicPassword.isBlank() || privatePassword.isBlank()) {
            throw new IllegalStateException("demo 프로필에는 DEMO_PUBLIC_PASSWORD와 DEMO_USER_PASSWORD가 모두 필요합니다.");
        }
        // 같으면 화면에 공개한 비밀번호로 관리자 계정까지 로그인할 수 있다.
        if (publicPassword.equals(privatePassword)) {
            throw new IllegalStateException("DEMO_PUBLIC_PASSWORD는 DEMO_USER_PASSWORD와 달라야 합니다.");
        }
        return new DemoAccounts(List.of(
                new DemoAccount(UserRole.CUSTOMER, customer, publicPassword),
                new DemoAccount(UserRole.REVIEWER, reviewer, publicPassword)));
    }
}
