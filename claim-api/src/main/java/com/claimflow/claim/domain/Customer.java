package com.claimflow.claim.domain;

/** @param rrn 복호화한 주민번호. 아직 등록되지 않았으면 null */
public record Customer(Long id, String name, String rrn, String phone) {

    /** record가 만들어 주는 toString은 모든 값을 담으므로, 로그에 찍혀도 개인정보가 나오지 않게 바꾼다. */
    @Override
    public String toString() {
        return "Customer[id=" + id + "]";
    }
}
