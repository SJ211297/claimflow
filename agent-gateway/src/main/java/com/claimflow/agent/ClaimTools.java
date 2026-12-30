package com.claimflow.agent;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Pattern;

import org.springaicommunity.mcp.annotation.McpTool;
import org.springaicommunity.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import com.claimflow.agent.ClaimApiClient.ClaimDetail;
import com.claimflow.agent.ClaimApiClient.ClaimPage;

/** AI 비서가 쓸 수 있는 기능 전부. 조회만 있으며, 돈과 계약이 바뀌는 일은 여기에 추가하지 않는다. */
@Component
class ClaimTools {

    private static final Pattern CLAIM_NO = Pattern.compile("CL-\\d{8}-\\d{6,}");

    private final ClaimApiClient claimApi;

    ClaimTools(ClaimApiClient claimApi) {
        this.claimApi = claimApi;
    }

    @McpTool(name = "get_my_claims",
            description = "고객 본인의 보험금 청구 목록을 최근 것부터 20건씩 조회한다. 청구번호를 모를 때 먼저 쓴다.",
            annotations = @McpTool.McpAnnotations(title = "내 청구 목록", readOnlyHint = true, destructiveHint = false,
                    idempotentHint = true, openWorldHint = false))
    public MyClaims getMyClaims(
            @McpToolParam(description = "페이지 번호. 0부터 시작하며, 생략하면 0이다.", required = false) Integer page) {
        ClaimPage found = claimApi.findClaims(BearerTokenFilter.currentAuthorization(),
                page == null ? 0 : Math.max(0, page));
        return new MyClaims(
                found.items().stream().map(claim -> new ClaimSummary(
                        claim.claimNo(), ClaimWords.status(claim.status()), claim.claimAmount(), claim.approvedAmount(),
                        ClaimWords.time(claim.createdAt()))).toList(),
                found.page(), found.hasNext());
    }

    @McpTool(name = "get_claim_status",
            description = "청구 한 건의 진행 과정, 다음 단계, 필요한 서류 안내, 부지급 사유를 조회한다. 금액의 단위는 원이다.",
            annotations = @McpTool.McpAnnotations(title = "청구 진행 상태", readOnlyHint = true, destructiveHint = false,
                    idempotentHint = true, openWorldHint = false))
    public ClaimStatus getClaimStatus(
            @McpToolParam(description = "청구번호. 예: CL-20261230-000001") String claimNo) {
        String normalized = claimNo == null ? "" : claimNo.trim().toUpperCase();
        // AI가 만든 값이 그대로 주소에 들어가므로 형식을 먼저 확인한다.
        if (!CLAIM_NO.matcher(normalized).matches()) {
            throw new ClaimApiException("청구번호는 CL-20261230-000001 형식입니다. get_my_claims로 확인해 주세요.");
        }
        ClaimDetail claim = claimApi.findClaim(BearerTokenFilter.currentAuthorization(), normalized);
        return new ClaimStatus(
                claim.claimNo(), ClaimWords.status(claim.status()), ClaimWords.nextStep(claim.status()),
                claim.claimAmount(), claim.approvedAmount(), ClaimWords.time(claim.createdAt()),
                claim.canSubmitDocument(),
                claim.documents().stream().map(document -> new SubmittedDocument(
                        ClaimWords.document(document.docType()), ClaimWords.time(document.receivedAt()))).toList(),
                claim.history().stream().map(entry -> new Step(
                        ClaimWords.status(entry.status()), ClaimWords.time(entry.changedAt()), entry.reason())).toList());
    }

    public record MyClaims(List<ClaimSummary> claims, int page, boolean hasNextPage) {
    }

    public record ClaimSummary(String claimNo, String status, BigDecimal claimAmount, BigDecimal approvedAmount,
                               String receivedAt) {
    }

    public record ClaimStatus(String claimNo, String status, String nextStep, BigDecimal claimAmount,
                              BigDecimal approvedAmount, String receivedAt, boolean customerCanSubmitDocument,
                              List<SubmittedDocument> submittedDocuments, List<Step> history) {
    }

    public record SubmittedDocument(String name, String receivedAt) {
    }

    /** @param messageFromReviewer 사람이 쓴 글이라 AI에게 내리는 지시처럼 보이는 문장이 섞일 수 있어, 이름으로 출처를 밝힌다 */
    public record Step(String status, String changedAt, String messageFromReviewer) {
    }
}
