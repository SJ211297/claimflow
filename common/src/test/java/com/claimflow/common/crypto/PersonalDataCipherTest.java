package com.claimflow.common.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PersonalDataCipherTest {

    private static final String RRN = "900230-1234567";

    private final PersonalDataCipher cipher = new PersonalDataCipher(randomKey(32));

    @Test
    void 암호화한_값은_원래대로_되돌릴_수_있고_같은_값도_매번_다르게_저장된다() {
        String first = cipher.encrypt(RRN);
        String second = cipher.encrypt(RRN);

        assertThat(first).isNotEqualTo(second).doesNotContain("900230");
        assertThat(cipher.decrypt(first)).isEqualTo(RRN);
        assertThat(cipher.decrypt(second)).isEqualTo(RRN);
    }

    @Test
    void 저장된_값이_한_비트라도_바뀌면_복호화를_거부한다() {
        byte[] stored = Base64.getDecoder().decode(cipher.encrypt(RRN));
        stored[stored.length - 1] ^= 1;

        assertThatThrownBy(() -> cipher.decrypt(Base64.getEncoder().encodeToString(stored)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 다른_키로는_복호화할_수_없다() {
        String encrypted = cipher.encrypt(RRN);

        assertThatThrownBy(() -> new PersonalDataCipher(randomKey(32)).decrypt(encrypted))
                .isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not base64!", "c2hvcnQ="})
    void 키가_없거나_잘못되면_시작할_때_멈추고_키_값은_메시지에_남기지_않는다(String key) {
        assertThatThrownBy(() -> new PersonalDataCipher(key))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("PII_ENCRYPTION_KEY")
                .satisfies(e -> assertThat(key.isEmpty() || !e.getMessage().contains(key)).isTrue());
    }

    private static String randomKey(int bytes) {
        byte[] key = new byte[bytes];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}
