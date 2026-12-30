package com.claimflow.claim.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** 서버를 켤 때와 매일 새벽에 데모 데이터를 처음 상태로 되돌린다. 개발용 DB에 잘못 연결했으면 여기서 시작이 멈춘다. */
@Component
@Profile("demo")
@Order(Ordered.HIGHEST_PRECEDENCE)
class DemoInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoInitializer.class);

    private final DemoDataResetter resetter;
    private final DemoDataMapper mapper;
    private final DemoAccounts accounts;
    private final PasswordEncoder passwordEncoder;

    DemoInitializer(DemoDataResetter resetter, DemoDataMapper mapper, DemoAccounts accounts,
                    PasswordEncoder passwordEncoder) {
        this.resetter = resetter;
        this.mapper = mapper;
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        reset();
        // 환경변수를 바꾸고 다시 켜도 화면에 보이는 비밀번호와 항상 같게 한다. 다른 계정은 DemoPasswordInitializer가 채운다.
        accounts.items().forEach(account ->
                mapper.updatePassword(account.username(), passwordEncoder.encode(account.password())));
    }

    @Scheduled(cron = "${demo.reset-cron}", zone = "Asia/Seoul")
    void reset() {
        resetter.reset();
        log.info("데모 데이터를 처음 상태로 되돌렸습니다.");
    }
}
