package com.solarvision.backend.security;

import com.solarvision.backend.common.exception.TooManyLoginAttemptsException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Slows down password guessing by counting FAILED sign-ins in a sliding time window.
 *
 * <ul>
 *   <li>per account and visitor (email + IP): a few tries, then that pair must wait.
 *       Keyed by the pair, so an attacker cannot lock a real user out from somewhere else.</li>
 *   <li>per visitor (IP): a higher limit across all emails, against trying many accounts.</li>
 * </ul>
 * A successful sign-in clears the count for that email + IP. The counts live in memory:
 * enough for one backend instance (a cluster would keep them in Redis instead).
 */
@Component
public class LoginAttemptLimiter {

    private final int maxPerAccount;
    private final int maxPerIp;
    private final Duration window;
    private final Clock clock;

    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();

    @Autowired
    public LoginAttemptLimiter(@Value("${app.login-limit.max-per-account:5}") int maxPerAccount,
                               @Value("${app.login-limit.max-per-ip:20}") int maxPerIp,
                               @Value("${app.login-limit.window:15m}") Duration window) {
        this(maxPerAccount, maxPerIp, window, Clock.systemUTC());
    }

    LoginAttemptLimiter(int maxPerAccount, int maxPerIp, Duration window, Clock clock) {
        this.maxPerAccount = maxPerAccount;
        this.maxPerIp = maxPerIp;
        this.window = window;
        this.clock = clock;
    }

    /** Throws {@link TooManyLoginAttemptsException} if this email + IP, or this IP, must wait. */
    public void checkAllowed(String email, String ip) {
        Instant now = clock.instant();
        long waitAccount = secondsToWait(accountKey(email, ip), maxPerAccount, now);
        long waitIp = secondsToWait(ipKey(ip), maxPerIp, now);
        long wait = Math.max(waitAccount, waitIp);
        if (wait > 0) {
            throw new TooManyLoginAttemptsException(wait);
        }
    }

    public void recordFailure(String email, String ip) {
        Instant now = clock.instant();
        add(accountKey(email, ip), now);
        add(ipKey(ip), now);
    }

    public void recordSuccess(String email, String ip) {
        failures.remove(accountKey(email, ip));
    }

    /** Forgets old failures every 10 minutes, so the map cannot grow forever. */
    @Scheduled(fixedDelay = 600_000)
    public void removeExpired() {
        Instant now = clock.instant();
        failures.entrySet().removeIf(entry -> {
            synchronized (entry.getValue()) {
                dropOld(entry.getValue(), now);
                return entry.getValue().isEmpty();
            }
        });
    }

    // ---------- helpers ----------

    private long secondsToWait(String key, int max, Instant now) {
        Deque<Instant> times = failures.get(key);
        if (times == null) {
            return 0;
        }
        synchronized (times) {
            dropOld(times, now);
            if (times.size() < max) {
                return 0;
            }
            // the oldest counted failure leaves the window first; then one more try is allowed
            Instant freeAt = times.peekFirst().plus(window);
            return Math.max(1, Duration.between(now, freeAt).toSeconds());
        }
    }

    private void add(String key, Instant now) {
        Deque<Instant> times = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (times) {
            dropOld(times, now);
            times.addLast(now);
        }
    }

    private void dropOld(Deque<Instant> times, Instant now) {
        Instant cutoff = now.minus(window);
        while (!times.isEmpty() && !times.peekFirst().isAfter(cutoff)) {
            times.pollFirst();
        }
    }

    private static String accountKey(String email, String ip) {
        String normalised = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        return "account:" + normalised + "|" + ip;
    }

    private static String ipKey(String ip) {
        return "ip:" + ip;
    }
}
