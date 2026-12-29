package com.claimflow.claim.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
import com.claimflow.claim.api.dto.ReviewDetailResponse;
import com.claimflow.claim.application.ClaimService;
import com.claimflow.claim.domain.Claim;
import com.claimflow.claim.domain.ClaimStatus;
import com.claimflow.claim.security.LoginUser;
import com.claimflow.common.response.ApiResponse;

/** 심사자용 API. 누가 처리했는지는 요청 값이 아니라 로그인한 계정으로 정한다. */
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

    @GetMapping("/{claimNo}")
    public ApiResponse<ReviewDetailResponse> get(@PathVariable String claimNo) {
        return ApiResponse.success(ReviewDetailResponse.from(claimService.getReviewDetail(claimNo)));
    }

    @PostMapping("/{claimNo}/request-documents")
    public ApiResponse<ClaimResponse> requestDocuments(@AuthenticationPrincipal LoginUser user,
                                                         @PathVariable String claimNo,
                                                         @Valid @RequestBody RequestDocumentsRequest request) {
        Claim claim = claimService.requestDocuments(claimNo, user.getUsername(), request.reason());
        return ApiResponse.success(ClaimResponse.from(claim));
    }

    @PostMapping("/{claimNo}/start-review")
    public ApiResponse<ClaimResponse> startReview(@AuthenticationPrincipal LoginUser user,
                                                    @PathVariable String claimNo) {
        Claim claim = claimService.startReview(claimNo, user.getUsername());
        return ApiResponse.success(ClaimResponse.from(claim));
    }

    @PostMapping("/{claimNo}/approve")
    public ApiResponse<ClaimResponse> approve(@AuthenticationPrincipal LoginUser user,
                                                @PathVariable String claimNo,
                                                @Valid @RequestBody ApproveRequest request) {
        Claim claim = claimService.approve(claimNo, user.getUsername(), request.approvedAmount());
        return ApiResponse.success(ClaimResponse.from(claim));
    }

    @PostMapping("/{claimNo}/reject")
    public ApiResponse<ClaimResponse> reject(@AuthenticationPrincipal LoginUser user,
                                               @PathVariable String claimNo,
                                               @Valid @RequestBody RejectRequest request) {
        Claim claim = claimService.reject(claimNo, user.getUsername(), request.reason());
        return ApiResponse.success(ClaimResponse.from(claim));
    }
}
