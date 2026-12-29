package com.claimflow.common.masking;

import java.util.regex.Pattern;

/**
 * 자유로운 문장 속에서 주민번호와 전화번호처럼 생긴 부분을 찾아 가린다.
 * 이름은 일반 단어와 구분할 수 없어 찾지 못한다. 그래서 개인정보를 로그에 남기지 않는 것이 먼저이고, 이것은 실수를 막는 마지막 장치다.
 */
public final class LogMasker {

    // 앞뒤에 숫자가 이어지면 다른 긴 번호이므로 건드리지 않는다. 월과 일 범위도 확인해 엉뚱한 숫자를 덜 가린다.
    private static final Pattern RRN = Pattern.compile(
            "(?<!\\d)(\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01]))[- ]?(\\d)\\d{6}(?!\\d)");
    private static final Pattern PHONE = Pattern.compile(
            "(?<!\\d)(01[016789])[-. ]?\\d{3,4}[-. ]?(\\d{4})(?!\\d)");

    private LogMasker() {
    }

    public static String mask(String text) {
        String masked = RRN.matcher(text).replaceAll("$1-$2******");
        return PHONE.matcher(masked).replaceAll("$1-****-$2");
    }
}
