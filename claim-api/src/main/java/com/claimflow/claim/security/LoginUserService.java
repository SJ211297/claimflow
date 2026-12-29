package com.claimflow.claim.security;

import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.claimflow.claim.infrastructure.persistence.UserAccountMapper;

@Service
public class LoginUserService implements UserDetailsService {

    private final UserAccountMapper userAccountMapper;

    public LoginUserService(UserAccountMapper userAccountMapper) {
        this.userAccountMapper = userAccountMapper;
    }

    @Override
    public LoginUser loadUserByUsername(String username) {
        return userAccountMapper.findByUsername(username)
                // 비밀번호가 아직 정해지지 않은 계정은 없는 계정과 같게 다룬다.
                .filter(account -> account.passwordHash() != null)
                .map(account -> new LoginUser(
                        account.username(), account.passwordHash(), account.role(), account.customerId()))
                .orElseThrow(() -> new UsernameNotFoundException("계정을 찾을 수 없습니다."));
    }
}
