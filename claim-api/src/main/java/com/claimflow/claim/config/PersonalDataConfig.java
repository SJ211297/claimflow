package com.claimflow.claim.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.claimflow.common.crypto.PersonalDataCipher;

/** 암호화 키는 주민번호를 다루는 claim-api만 갖는다. 배치에는 필요 없으므로 주지 않는다. */
@Configuration
public class PersonalDataConfig {

    @Bean
    PersonalDataCipher personalDataCipher(@Value("${pii.encryption-key}") String base64Key) {
        return new PersonalDataCipher(base64Key);
    }
}
