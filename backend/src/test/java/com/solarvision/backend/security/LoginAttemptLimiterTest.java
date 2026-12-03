package com.solarvision.backend.security;

import com.solarvision.backend.common.exception.TooManyLoginAttemptsException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginAttemptLimiterTest {

    private static final String EMAIL = "engineer@example.com";
    private static final String IP = "203.0.113.7";

    /** A clock the test can move forward. */
    private static class TestClock extends Clock {
        private Instant now = Instant.parse("2026-12-01T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override public Instant instant() { return now; }
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
    }

    private final TestClock clock = new TestClock();
    // 3 tries per email + IP, 5 per IP, within 15 minutes
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(3, 5, Duration.ofMinutes(15), clock);

    private void fail(String email, String ip, int times) {
        for (int i = 0; i < times; i++) {
            limiter.recordFailure(email, ip);
        }
    }

    @Test
    void allowsSignIn_belowTheLimit() {
        fail(EMAIL, IP, 2);

        assertThatCode(() -> limiter.checkAllowed(EMAIL, IP)).doesNotThrowAnyException();
    }

    @Test
    void blocksTheAccountAndIp_afterTooManyFailures_withRetryTime() {
        fail(EMAIL, IP, 3);

        assertThatThrownBy(() -> limiter.checkAllowed(EMAIL, IP))
                .isInstanceOf(TooManyLoginAttemptsException.class)
                .hasMessage("Too many sign-in attempts. Please try again in 15 minutes.")
                .satisfies(ex -> assertThat(((TooManyLoginAttemptsException) ex).getRetryAfterSeconds())
                        .isEqualTo(900));
    }

    @Test
    void emailIsMatched_withoutCaseOrSpaces() {
        fail("Engineer@Example.com ", IP, 3);

        assertThatThrownBy(() -> limiter.checkAllowed(EMAIL, IP))
                .isInstanceOf(TooManyLoginAttemptsException.class);
    }

    @Test
    void sameAccount_fromAnotherIp_isNotBlocked() {
        // an attacker must not be able to lock a real user out
        fail(EMAIL, IP, 3);

        assertThatCode(() -> limiter.checkAllowed(EMAIL, "198.51.100.1")).doesNotThrowAnyException();
    }

    @Test
    void allowsAgain_afterTheWindowHasPassed() {
        fail(EMAIL, IP, 3);

        clock.advance(Duration.ofMinutes(15));

        assertThatCode(() -> limiter.checkAllowed(EMAIL, IP)).doesNotThrowAnyException();
    }

    @Test
    void successfulSignIn_clearsTheAccountCount() {
        fail(EMAIL, IP, 2);
        limiter.recordSuccess(EMAIL, IP);
        fail(EMAIL, IP, 2);

        assertThatCode(() -> limiter.checkAllowed(EMAIL, IP)).doesNotThrowAnyException();
    }

    @Test
    void blocksAnIp_thatTriesManyDifferentAccounts() {
        fail("a@example.com", IP, 2);
        fail("b@example.com", IP, 2);
        fail("c@example.com", IP, 1);

        // a new email from the same IP is refused: 5 failures from this IP
        assertThatThrownBy(() -> limiter.checkAllowed("new@example.com", IP))
                .isInstanceOf(TooManyLoginAttemptsException.class);
    }

    @Test
    void removeExpired_forgetsOldFailures() {
        fail(EMAIL, IP, 3);
        clock.advance(Duration.ofMinutes(16));

        limiter.removeExpired();

        assertThatCode(() -> limiter.checkAllowed(EMAIL, IP)).doesNotThrowAnyException();
    }
}
