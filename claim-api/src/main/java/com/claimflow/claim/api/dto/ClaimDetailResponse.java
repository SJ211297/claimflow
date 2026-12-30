package com.claimflow.claim.api.dto;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.claimflow.claim.application.ClaimDetail;
import com.claimflow.claim.domain.ClaimStatus;
import com.claimflow.claim.domain.ClaimTransition;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

/**
 * 고객이 보는 청구 상세. ClaimResponse의 필드를 그대로 펼치고 고객 정보와 진행 과정을 더한다.
 * ClaimResponse에 직접 넣지 않은 이유: 접수 응답은 멱등성 처리를 위해 DB에 저장되므로 개인정보가 섞이면 안 된다.
 *
 * @param canSubmitDocument 지금 서류를 낼 수 있는지. 화면이 상태 규칙을 따로 갖지 않게 서버가 알려 준다.
 */
public record ClaimDetailResponse(
        @JsonUnwrapped ClaimResponse claim,
        CustomerResponse customer,
        boolean canSubmitDocument,
        List<SubmittedDocument> documents,
        List<Progress> history
) {

    public static ClaimDetailResponse from(ClaimDetail detail) {
        return new ClaimDetailResponse(
                ClaimResponse.from(detail.claim()),
                CustomerResponse.from(detail.customer()),
                detail.claim().acceptsCustomerDocument(),
                detail.documents().stream().map(SubmittedDocument::from).toList(),
                detail.history().stream().map(Progress::from).toList());
    }

    /** 고객에게 보여 줄 진행 과정. 심사자의 계정 이름은 빼고, 사유는 고객에게 알리려고 쓴 것만 남긴다. */
    public record Progress(ClaimStatus status, String reason, LocalDateTime changedAt) {

        private static final Set<ClaimStatus> REASON_FOR_CUSTOMER =
                EnumSet.of(ClaimStatus.DOC_REQUESTED, ClaimStatus.REJECTED);

        static Progress from(ClaimTransition transition) {
            ClaimStatus status = transition.toStatus();
            return new Progress(status, REASON_FOR_CUSTOMER.contains(status) ? transition.reason() : null,
                    transition.changedAt());
        }
    }
}
