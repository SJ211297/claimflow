package com.claimflow.claim.api.dto;

import com.claimflow.claim.domain.Customer;
import com.claimflow.common.masking.MaskType;
import com.claimflow.common.masking.Masked;

public record CustomerResponse(
        @Masked(type = MaskType.NAME) String name,
        @Masked(type = MaskType.RRN) String rrn,
        @Masked(type = MaskType.PHONE) String phone
) {
    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(customer.name(), customer.rrn(), customer.phone());
    }
}
