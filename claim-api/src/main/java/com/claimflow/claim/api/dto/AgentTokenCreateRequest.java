package com.claimflow.claim.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** @param name 어디에 쓰는 토큰인지 구분하려고 고객이 붙이는 이름 */
public record AgentTokenCreateRequest(@NotBlank @Size(max = 50) String name) {
}
