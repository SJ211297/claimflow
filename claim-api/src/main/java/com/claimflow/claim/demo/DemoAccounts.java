package com.claimflow.claim.demo;

import java.util.List;

/** demo 프로필에서만 만들어지는 체험 계정 목록. */
public record DemoAccounts(List<DemoAccount> items) {
}
