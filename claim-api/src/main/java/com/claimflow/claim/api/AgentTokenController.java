package com.claimflow.claim.api;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.claimflow.claim.api.dto.AgentTokenCreateRequest;
import com.claimflow.claim.infrastructure.persistence.AgentToken;
import com.claimflow.claim.security.AgentTokenService;
import com.claimflow.claim.security.LoginUser;
import com.claimflow.common.response.ApiResponse;

/** 고객이 AI 비서용 토큰을 관리한다. 직접 로그인했을 때만 쓸 수 있고, 토큰으로 토큰을 만들 수는 없다. */
@RestController
@RequestMapping("/api/v1/agent-tokens")
public class AgentTokenController {

    private final AgentTokenService agentTokenService;

    public AgentTokenController(AgentTokenService agentTokenService) {
        this.agentTokenService = agentTokenService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AgentTokenService.IssuedToken> issue(@AuthenticationPrincipal LoginUser user,
                                                            @Valid @RequestBody AgentTokenCreateRequest request) {
        return ApiResponse.success(agentTokenService.issue(user.getUsername(), request.name().trim()));
    }

    @GetMapping
    public ApiResponse<List<AgentToken>> list(@AuthenticationPrincipal LoginUser user) {
        return ApiResponse.success(agentTokenService.findUsable(user.getUsername()));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> revoke(@AuthenticationPrincipal LoginUser user, @PathVariable long id) {
        agentTokenService.revoke(user.getUsername(), id);
        return ApiResponse.success(null);
    }
}
