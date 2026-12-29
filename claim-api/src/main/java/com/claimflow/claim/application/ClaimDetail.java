package com.claimflow.claim.application;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.Customer;

public record ClaimDetail(Claim claim, Customer customer) {
}
