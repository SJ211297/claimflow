package com.claimflow.hospital;

public class HospitalUnavailableException extends RuntimeException {

    public HospitalUnavailableException() {
        super("병원 시스템을 일시적으로 사용할 수 없습니다.");
    }
}
