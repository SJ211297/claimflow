package com.claimflow.hospital;

public class RequestIdReusedException extends RuntimeException {

    public RequestIdReusedException() {
        super("이미 다른 내용의 요청에 사용한 요청 ID입니다.");
    }
}
