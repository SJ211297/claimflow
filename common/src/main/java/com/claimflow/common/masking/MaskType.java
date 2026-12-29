package com.claimflow.common.masking;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 개인정보 종류별로 가리는 방법. 형식이 예상과 다르면 원본이 새지 않도록 전체를 가린다. */
public enum MaskType {

    /** 김가상 → 김*상 */
    NAME {
        @Override
        public String mask(String value) {
            int length = value.length();
            if (length <= 1) {
                return hideAll(value);
            }
            if (length == 2) {
                return value.charAt(0) + "*";
            }
            return value.charAt(0) + "*".repeat(length - 2) + value.charAt(length - 1);
        }
    },

    /** 900101-1234567 → 900101-1****** */
    RRN {
        private static final Pattern FORMAT = Pattern.compile("(\\d{6})-?(\\d)\\d{6}");

        @Override
        public String mask(String value) {
            Matcher matcher = FORMAT.matcher(value);
            return matcher.matches() ? matcher.group(1) + "-" + matcher.group(2) + "******" : hideAll(value);
        }
    },

    /** 010-1234-5678 → 010-****-5678 */
    PHONE {
        private static final Pattern FORMAT = Pattern.compile("(01\\d)-?\\d{3,4}-?(\\d{4})");

        @Override
        public String mask(String value) {
            Matcher matcher = FORMAT.matcher(value);
            return matcher.matches() ? matcher.group(1) + "-****-" + matcher.group(2) : hideAll(value);
        }
    };

    public abstract String mask(String value);

    private static String hideAll(String value) {
        return "*".repeat(value.length());
    }
}
