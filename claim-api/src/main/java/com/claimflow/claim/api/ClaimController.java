package com.claimflow.claim.api;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.claimflow.claim.api.dto.ClaimCreateRequest;
import com.claimflow.claim.api.dto.ClaimResponse;
import com.claimflow.claim.api.dto.DocumentResponse;
import com.claimflow.claim.api.dto.DocumentSubmitRequest;
import com.claimflow.claim.application.ClaimService;
import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimDocument;
import com.claimflow.common.response.ApiResponse;

@RestController
@RequestMapping("/api/v1/claims")
public class ClaimController {

    private final ClaimService claimService;

    public ClaimController(ClaimService claimService) {
        this.claimService = claimService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ClaimResponse> create(@Valid @RequestBody ClaimCreateRequest request) {
        Claim claim = claimService.createClaim(request.policyId(), request.claimAmount());
        return ApiResponse.success(ClaimResponse.from(claim));
    }

    @GetMapping("/{claimNo}")
    public ApiResponse<ClaimResponse> get(@PathVariable String claimNo) {
        Claim claim = claimService.getClaim(claimNo);
        return ApiResponse.success(ClaimResponse.from(claim));
    }

    @PostMapping("/{claimNo}/documents")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<DocumentResponse> submitDocument(@PathVariable String claimNo,
                                                        @Valid @RequestBody DocumentSubmitRequest request) {
        ClaimDocument document = claimService.submitDocument(claimNo, request.docType());
        return ApiResponse.success(DocumentResponse.of(claimNo, document));
    }
}
