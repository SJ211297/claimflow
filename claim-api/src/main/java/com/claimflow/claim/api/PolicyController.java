package com.claimflow.claim.api;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.claimflow.claim.api.dto.PolicyResponse;
import com.claimflow.claim.application.ClaimService;
import com.claimflow.claim.security.LoginUser;
import com.claimflow.common.response.ApiResponse;

/** 고객이 청구할 계약을 고를 때 쓴다. */
@RestController
@RequestMapping("/api/v1/policies")
public class PolicyController {

    private final ClaimService claimService;

    public PolicyController(ClaimService claimService) {
        this.claimService = claimService;
    }

    @GetMapping
    public ApiResponse<List<PolicyResponse>> list(@AuthenticationPrincipal LoginUser user) {
        return ApiResponse.success(
                claimService.findOwnPolicies(user.getCustomerId()).stream().map(PolicyResponse::from).toList());
    }
}
