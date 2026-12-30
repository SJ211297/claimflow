package com.claimflow.claim.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/**
 * 세션 쿠키로 로그인을 유지한다. 브라우저가 쿠키를 자동으로 보내는 점을 악용하는 CSRF 공격을 막기 위해,
 * 데이터를 바꾸는 요청은 로그인할 때 받은 토큰을 헤더에 함께 보내야 한다.
 */
@Configuration
public class SecurityConfig {

    private static final String LOGIN_URL = "/api/v1/auth/login";

    /**
     * 토큰을 보낸 요청(AI 비서)에만 적용하는 규칙. 허용할 조회 두 개만 적고 나머지는 모두 막으므로,
     * 앞으로 API를 추가해도 AI에게 저절로 열리지 않는다. 쿠키를 쓰지 않아 CSRF 토큰은 필요 없다.
     */
    @Bean
    @Order(1)
    SecurityFilterChain agentFilterChain(HttpSecurity http, SecurityResponseHandler handler,
                                         AgentTokenService tokenService, AgentCallLimiter limiter) throws Exception {
        return http
                .securityMatcher(AgentTokenFilter::hasToken)
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.GET, "/api/v1/claims", "/api/v1/claims/*")
                        .hasRole(AgentAuthentication.ROLE)
                        .anyRequest().denyAll())
                .addFilterBefore(new AgentTokenFilter(tokenService, limiter, handler),
                        UsernamePasswordAuthenticationFilter.class)
                // 쿠키가 함께 와도 세션을 건드리지 않는다. 기본값은 인증할 때 세션 번호를 바꿔서 브라우저의 로그인이 풀린다.
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                        .sessionFixation(fixation -> fixation.none()))
                .csrf(csrf -> csrf.disable())
                .logout(logout -> logout.disable())
                .exceptionHandling(errors -> errors.accessDeniedHandler(handler::agentDenied))
                .requestCache(cache -> cache.disable())
                .build();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityResponseHandler handler,
                                            LoginAttemptLimiter limiter) throws Exception {
        return http
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/demo-accounts").permitAll()
                        .requestMatchers("/api/v1/claims/**", "/api/v1/policies/**", "/api/v1/agent-tokens/**")
                        .hasRole(UserRole.CUSTOMER.name())
                        .requestMatchers("/api/v1/review/**").hasRole(UserRole.REVIEWER.name())
                        .requestMatchers("/api/v1/admin/**").hasRole(UserRole.ADMIN.name())
                        .anyRequest().authenticated())
                .formLogin(login -> login
                        .loginProcessingUrl(LOGIN_URL)
                        .successHandler(handler::loginSucceeded)
                        .failureHandler(handler::loginFailed))
                .addFilterBefore(
                        new LoginAttemptFilter(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, LOGIN_URL), limiter, handler),
                        UsernamePasswordAuthenticationFilter.class)
                .logout(logout -> logout
                        .logoutUrl("/api/v1/auth/logout")
                        .logoutSuccessHandler(handler::loggedOut))
                // 로그인 전에는 받아 둔 토큰이 없다.
                .csrf(csrf -> csrf.ignoringRequestMatchers(LOGIN_URL))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(handler::unauthenticated)
                        .accessDeniedHandler(handler::accessDenied))
                // 로그인 뒤 원래 주소로 돌려보내는 기능은 API에 필요 없다. 끄지 않으면 401마다 세션이 생긴다.
                .requestCache(cache -> cache.disable())
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
