package com.claimflow.claim.security;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.claimflow.claim.infrastructure.persistence.UserAccountMapper;

/** Flyway가 만든 데모 계정의 비밀번호를 환경변수 값으로 채운다. 이미 정해진 비밀번호는 바꾸지 않는다. */
@Component
public class DemoPasswordInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoPasswordInitializer.class);

    private final UserAccountMapper userAccountMapper;
    private final PasswordEncoder passwordEncoder;
    private final String demoPassword;

    public DemoPasswordInitializer(UserAccountMapper userAccountMapper, PasswordEncoder passwordEncoder,
                                   @Value("${demo.user-password}") String demoPassword) {
        this.userAccountMapper = userAccountMapper;
        this.passwordEncoder = passwordEncoder;
        this.demoPassword = demoPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> usernames = userAccountMapper.findUsernamesWithoutPassword();
        if (usernames.isEmpty()) {
            return;
        }
        if (demoPassword.isBlank()) {
            log.warn("DEMO_USER_PASSWORD가 없어 데모 계정으로 로그인할 수 없습니다: {}", usernames);
            return;
        }
        usernames.forEach(name -> userAccountMapper.fillPasswordIfAbsent(name, passwordEncoder.encode(demoPassword)));
        log.info("데모 계정 {}개의 비밀번호를 설정했습니다.", usernames.size());
    }
}
