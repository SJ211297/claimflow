package com.claimflow.agent;

/** 코드 값을 AI가 고객에게 그대로 말할 수 있는 우리말로 바꾼다. 모르는 값은 틀리게 옮기지 않고 그대로 둔다. */
final class ClaimWords {

    private ClaimWords() {
    }

    static String status(String code) {
        return switch (code) {
            case "RECEIVED" -> "접수";
            case "DOC_REQUESTED" -> "서류 보완 요청";
            case "UNDER_REVIEW" -> "심사 중";
            case "APPROVED" -> "승인";
            case "REJECTED" -> "부지급";
            case "PAID" -> "지급 완료";
            default -> code;
        };
    }

    static String nextStep(String code) {
        return switch (code) {
            case "RECEIVED" -> "담당자가 심사를 시작하기를 기다리고 있습니다.";
            case "DOC_REQUESTED" -> "심사를 이어 가려면 서류가 더 필요합니다. 고객이 ClaimFlow 화면에서 제출해야 합니다.";
            case "UNDER_REVIEW" -> "담당자가 심사하고 있습니다.";
            case "APPROVED" -> "승인되었습니다. 다음 정산 때 지급됩니다.";
            case "REJECTED" -> "지급하지 않는 것으로 결정되었습니다.";
            case "PAID" -> "보험금을 지급했습니다.";
            default -> "ClaimFlow 화면에서 확인해 주세요.";
        };
    }

    static String document(String code) {
        return switch (code) {
            case "DIAGNOSIS" -> "진단서";
            case "RECEIPT" -> "진료비 영수증";
            case "ADMISSION_CERTIFICATE" -> "입퇴원 확인서";
            case "ETC" -> "기타 서류";
            default -> code;
        };
    }

    /** 2026-12-30T10:50:11.123 → 2026-12-30 10:50 */
    static String time(String value) {
        return value.length() < 16 ? value : value.substring(0, 16).replace('T', ' ');
    }
}
