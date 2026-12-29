package com.claimflow.claim.security;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;

/**
 * 비밀번호를 계속 바꿔 가며 시도하는 것을 막는다. 접속한 곳(IP)과 아이디를 묶어서 센다.
 * - 아이디만으로 세면: 누구나 일부러 틀려서 다른 사람의 로그인을 막을 수 있다.
 * - IP만으로 세면: 아는 계정으로 로그인해 횟수를 지우면서 다른 계정을 계속 시도할 수 있다.
 */
@Component
public class LoginAttemptLimiter {

    // 계정 이름은 50자까지다. 더 긴 값은 어차피 없는 계정이므로 잘라서 메모리를 아낀다.
    private static final int MAX_USERNAME = 51;

    private final int maxAttempts;
    private final Duration window;
    private final Cache<Key, AtomicInteger> attempts;

    @Autowired
    public LoginAttemptLimiter(@Value("${login.max-attempts}") int maxAttempts,
                               @Value("${login.window}") Duration window) {
        this(maxAttempts, window, Ticker.systemTicker());
    }

    LoginAttemptLimiter(int maxAttempts, Duration window, Ticker ticker) {
        this.maxAttempts = maxAttempts;
        this.window = window;
        // 첫 시도부터 window가 지나면 사라진다. 개수도 제한해 아이디를 무작위로 보내도 메모리가 계속 늘지 않는다.
        this.attempts = Caffeine.newBuilder().expireAfterWrite(window).maximumSize(10_000).ticker(ticker).build();
    }

    /** 비밀번호를 확인하기 전에 먼저 센다. 실패한 뒤에 세면 동시에 보낸 요청이 모두 제한을 통과한다. */
    public Result tryAttempt(String ip, String username) {
        int count = attempts.get(key(ip, username), k -> new AtomicInteger()).incrementAndGet();
        if (count <= maxAttempts) {
            return Result.ALLOWED;
        }
        return count == maxAttempts + 1 ? Result.JUST_BLOCKED : Result.BLOCKED;
    }

    public void reset(String ip, String username) {
        attempts.invalidate(key(ip, username));
    }

    public Duration window() {
        return window;
    }

    private static Key key(String ip, String username) {
        // Spring Security도 앞뒤 공백을 지우고 비교한다. 맞추지 않으면 공백을 붙여 제한을 피할 수 있다.
        String name = username == null ? "" : username.trim();
        return new Key(ip, name.length() <= MAX_USERNAME ? name : name.substring(0, MAX_USERNAME));
    }

    /** JUST_BLOCKED는 막히기 시작한 첫 요청이다. 감사 로그를 한 번만 남기는 데 쓴다. */
    public enum Result {
        ALLOWED, JUST_BLOCKED, BLOCKED
    }

    private record Key(String ip, String username) {
    }
}
