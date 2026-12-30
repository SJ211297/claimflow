package com.claimflow.claim.application;

import java.util.List;

import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimDocument;
import com.claimflow.claim.domain.ClaimTransition;
import com.claimflow.claim.domain.Customer;

public record ClaimDetail(
        Claim claim,
        Customer customer,
        List<ClaimDocument> documents,
        List<ClaimTransition> history
) {
}
