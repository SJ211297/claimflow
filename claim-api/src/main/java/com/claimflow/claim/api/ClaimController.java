package com.claimflow.claim.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.claimflow.claim.api.dto.ClaimCreateRequest;
import com.claimflow.claim.api.dto.ClaimDetailResponse;
import com.claimflow.claim.api.dto.ClaimResponse;
import com.claimflow.claim.api.dto.DocumentResponse;
import com.claimflow.claim.api.dto.DocumentSubmitRequest;
import com.claimflow.claim.application.ClaimService;
import com.claimflow.claim.application.IdempotencyService;
import com.claimflow.claim.domain.ClaimDocument;
import com.claimflow.common.response.ApiResponse;

@RestController
@RequestMapping("/api/v1/claims")
public class ClaimController {

    private final ClaimService claimService;
    private final IdempotencyService idempotencyService;

    public ClaimController(ClaimService claimService, IdempotencyService idempotencyService) {
        this.claimService = claimService;
        this.idempotencyService = idempotencyService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ClaimResponse> create(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
            @Valid @RequestBody ClaimCreateRequest request) {
        ClaimResponse response = idempotencyService.execute(
                idempotencyKey, request.canonicalContent(), ClaimResponse.class,
                () -> ClaimResponse.from(claimService.createClaim(request.policyId(), request.claimAmount())));
        return ApiResponse.success(response);
    }

    @GetMapping("/{claimNo}")
    public ApiResponse<ClaimDetailResponse> get(@PathVariable String claimNo) {
        return ApiResponse.success(ClaimDetailResponse.from(claimService.getClaimDetail(claimNo)));
    }

    @PostMapping("/{claimNo}/documents")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<DocumentResponse> submitDocument(@PathVariable String claimNo,
                                                        @Valid @RequestBody DocumentSubmitRequest request) {
        ClaimDocument document = claimService.submitDocument(claimNo, request.docType());
        return ApiResponse.success(DocumentResponse.of(claimNo, document));
    }
}
