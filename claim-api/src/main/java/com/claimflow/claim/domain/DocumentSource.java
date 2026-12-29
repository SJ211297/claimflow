package com.claimflow.claim.domain;

/** 서류를 누가 보냈는지. HOSPITAL은 외부 서류 연계(4단계)에서 쓴다. */
public enum DocumentSource {
    CUSTOMER,
    HOSPITAL
}
