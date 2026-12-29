package com.claimflow.claim.api.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.claimflow.claim.application.ReviewDetail;
import com.claimflow.claim.domain.ClaimDocument;
import com.claimflow.claim.domain.ClaimStatus;
import com.claimflow.claim.domain.ClaimTransition;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

/** @param nextStatuses 지금 상태에서 바꿀 수 있는 상태. 화면이 상태 규칙을 따로 갖지 않고 이 값으로 버튼을 보여 준다. */
public record ReviewDetailResponse(
        @JsonUnwrapped ClaimResponse claim,
        CustomerResponse customer,
        BigDecimal approvalLimit,
        List<ClaimStatus> nextStatuses,
        List<Document> documents,
        List<ClaimTransition> history
) {
    public static ReviewDetailResponse from(ReviewDetail review) {
        return new ReviewDetailResponse(
                ClaimResponse.from(review.detail().claim()),
                CustomerResponse.from(review.detail().customer()),
                review.approvalLimit(),
                review.detail().claim().nextStatuses(),
                review.documents().stream().map(Document::from).toList(),
                review.history());
    }

    public record Document(String docType, String source, LocalDateTime receivedAt) {

        static Document from(ClaimDocument document) {
            return new Document(document.docType().name(), document.source().name(), document.receivedAt());
        }
    }
}
