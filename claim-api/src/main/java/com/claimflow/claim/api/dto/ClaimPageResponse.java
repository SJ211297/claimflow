package com.claimflow.claim.api.dto;

import java.util.List;

import com.claimflow.claim.domain.Claim;

/** 전체 건수 대신 다음 페이지가 있는지만 알려 준다. 건수가 많아지면 COUNT가 목록 조회보다 비싸지기 때문이다. */
public record ClaimPageResponse(
        List<ClaimResponse> items,
        int page,
        int size,
        boolean hasNext
) {

    /** @param claims 다음 페이지가 있는지 알기 위해 size보다 1건 더 조회한 결과 */
    public static ClaimPageResponse of(List<Claim> claims, int page, int size) {
        List<ClaimResponse> items = claims.stream().limit(size).map(ClaimResponse::from).toList();
        return new ClaimPageResponse(items, page, size, claims.size() > size);
    }
}
