package com.claimflow.claim.config;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/** 메인 클래스에 두면 DB 없이 컨트롤러만 띄우는 테스트에서도 매퍼를 만들려다 실패하므로 분리한다. */
@Configuration
@MapperScan("com.claimflow.claim.infrastructure.persistence")
public class PersistenceConfig {
}
