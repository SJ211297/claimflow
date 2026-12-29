package com.claimflow.claim.application;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.claimflow.claim.infrastructure.persistence.CustomerRepository;

/** Flyway가 만든 더미 고객의 주민번호를 암호화해 채운다. SQL로는 암호화할 수 없어 앱이 시작할 때 한다. */
@Component
public class DummyRrnInitializer implements ApplicationRunner {

    private final CustomerRepository customerRepository;

    public DummyRrnInitializer(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        // 없는 날짜인 2월 30일로 만들어, 실제 사람의 번호와 절대 겹치지 않는다.
        customerRepository.fillRrnIfAbsent("010-0000-0001", "900230-1234567");
        customerRepository.fillRrnIfAbsent("010-0000-0002", "850230-2345678");
    }
}
