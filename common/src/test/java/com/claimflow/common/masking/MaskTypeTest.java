package com.claimflow.common.masking;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.databind.ObjectMapper;

class MaskTypeTest {

    @ParameterizedTest
    @CsvSource({
            "RRN, 900230-1234567, 900230-1******",
            "RRN, 9002301234567, 900230-1******",
            "PHONE, 010-0000-0001, 010-****-0001",
            "PHONE, 01000000001, 010-****-0001",
            "NAME, 김가상, 김*상",
            "NAME, 이더, 이*",
            "NAME, 가나다라, 가**라",
    })
    void 종류에_맞게_가린다(MaskType type, String value, String expected) {
        assertThat(type.mask(value)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"RRN, 900230-12345", "PHONE, 02-000-0001", "NAME, 김"})
    void 형식이_예상과_다르면_전체를_가린다(MaskType type, String value) {
        assertThat(type.mask(value)).isEqualTo("*".repeat(value.length()));
    }

    @Test
    void 어노테이션을_붙인_필드만_JSON에서_가려진다() throws Exception {
        String json = new ObjectMapper().writeValueAsString(new Sample("900230-1234567", null, "그대로"));

        assertThat(json).isEqualTo("{\"rrn\":\"900230-1******\",\"phone\":null,\"memo\":\"그대로\"}");
    }

    record Sample(@Masked(type = MaskType.RRN) String rrn, @Masked(type = MaskType.PHONE) String phone, String memo) {
    }
}
