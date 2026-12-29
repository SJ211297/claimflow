package com.claimflow.claim.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.claimflow.claim.api.dto.ApproveRequest;
import com.claimflow.claim.api.dto.ClaimPageResponse;
import com.claimflow.claim.api.dto.ClaimResponse;
import com.claimflow.claim.api.dto.RejectRequest;
import com.claimflow.claim.api.dto.RequestDocumentsRequest;
import com.claimflow.claim.api.dto.StartReviewRequest;
import com.claimflow.claim.application.ClaimService;
import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimStatus;
import com.claimflow.common.response.ApiResponse;

/**
 * 심사자가 호출하는 상태 전이 API. 1단계에는 인증/권한이 아직 없어 actor를 요청 바디로 받는다
 * (5단계에서 Spring Security 도입 시 인증 principal로 대체 예정).
 */
@RestController
@RequestMapping("/api/v1/review/claims")
public class ReviewController {

    private final ClaimService claimService;

    public ReviewController(ClaimService claimService) {
        this.claimService = claimService;
    }

    @GetMapping
    public ApiResponse<ClaimPageResponse> list(@RequestParam(defaultValue = "UNDER_REVIEW") ClaimStatus status,
                                               @RequestParam(defaultValue = "0") @Min(0) int page,
                                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success(
                ClaimPageResponse.of(claimService.findPageWithOneMore(status, page, size), page, size));
    }

    @PostMapping("/{claimNo}/request-documents")
    public ApiResponse<ClaimResponse> requestDocuments(@PathVariable String claimNo,
                                                         @Valid @RequestBody RequestDocumentsRequest request) {
        Claim claim = claimService.requestDocuments(claimNo, request.actor(), request.reason());
        return ApiResponse.success(ClaimResponse.from(claim));
    }

    @PostMapping("/{claimNo}/start-review")
    public ApiResponse<ClaimResponse> startReview(@PathVariable String claimNo,
                                                    @Valid @RequestBody StartReviewRequest request) {
        Claim claim = claimService.startReview(claimNo, request.actor());
        return ApiResponse.success(ClaimResponse.from(claim));
    }

    @PostMapping("/{claimNo}/approve")
    public ApiResponse<ClaimResponse> approve(@PathVariable String claimNo,
                                                @Valid @RequestBody ApproveRequest request) {
        Claim claim = claimService.approve(claimNo, request.actor(), request.approvedAmount());
        return ApiResponse.success(ClaimResponse.from(claim));
    }

    @PostMapping("/{claimNo}/reject")
    public ApiResponse<ClaimResponse> reject(@PathVariable String claimNo,
                                               @Valid @RequestBody RejectRequest request) {
        Claim claim = claimService.reject(claimNo, request.actor(), request.reason());
        return ApiResponse.success(ClaimResponse.from(claim));
    }
}
