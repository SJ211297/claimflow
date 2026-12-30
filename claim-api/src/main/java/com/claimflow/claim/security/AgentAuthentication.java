package com.claimflow.claim.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;

/** 토큰으로 들어온 AI 비서. 고객을 대신하지만 고객 권한(ROLE_CUSTOMER)은 주지 않는다. */
public class AgentAuthentication extends AbstractAuthenticationToken {

    private static final long serialVersionUID = 1L;
    static final String ROLE = "AGENT";

    private final transient LoginUser owner;

    AgentAuthentication(LoginUser owner) {
        super(AuthorityUtils.createAuthorityList("ROLE_" + ROLE));
        this.owner = owner;
        setAuthenticated(true);
    }

    @Override
    public LoginUser getPrincipal() {
        return owner;
    }

    @Override
    public Object getCredentials() {
        return null;
    }
}
