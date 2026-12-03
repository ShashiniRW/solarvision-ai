package com.solarvision.backend.user;

import com.solarvision.backend.common.exception.InvalidCredentialsException;
import com.solarvision.backend.common.exception.TooManyLoginAttemptsException;
import com.solarvision.backend.security.LoginAttemptLimiter;
import com.solarvision.backend.user.dto.LoginRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    private static final String EMAIL = "engineer@example.com";
    private static final String PASSWORD = "some-password";
    private static final String VISITOR_IP = "203.0.113.7";

    @Mock
    private UserService userService;

    @Mock
    private LoginAttemptLimiter loginAttemptLimiter;

    @InjectMocks
    private AuthController controller;

    private LoginRequest loginRequest() {
        LoginRequest request = new LoginRequest();
        request.setEmail(EMAIL);
        request.setPassword(PASSWORD);
        return request;
    }

    private MockHttpServletRequest fromVisitor() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.setRemoteAddr("172.18.0.5"); // the frontend container
        request.addHeader("X-Forwarded-For", VISITOR_IP);
        return request;
    }

    @Test
    void successfulLogin_clearsFailures() {
        when(userService.login(EMAIL, PASSWORD)).thenReturn("the-token");

        assertThat(controller.login(loginRequest(), fromVisitor()).getStatusCode().value()).isEqualTo(200);
        verify(loginAttemptLimiter).recordSuccess(EMAIL, VISITOR_IP);
    }

    @Test
    void failedLogin_isCounted_forTheVisitorIp() {
        when(userService.login(EMAIL, PASSWORD)).thenThrow(new InvalidCredentialsException());

        assertThatThrownBy(() -> controller.login(loginRequest(), fromVisitor()))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(loginAttemptLimiter).recordFailure(EMAIL, VISITOR_IP);
    }

    @Test
    void blockedVisitor_isRefused_beforeThePasswordIsChecked() {
        doThrow(new TooManyLoginAttemptsException(600))
                .when(loginAttemptLimiter).checkAllowed(EMAIL, VISITOR_IP);

        assertThatThrownBy(() -> controller.login(loginRequest(), fromVisitor()))
                .isInstanceOf(TooManyLoginAttemptsException.class);
        verify(userService, never()).login(any(), any());
    }

    @Test
    void clientIp_usesTheFirstForwardedAddress_orTheDirectAddress() {
        MockHttpServletRequest forwarded = new MockHttpServletRequest();
        forwarded.addHeader("X-Forwarded-For", "203.0.113.7, 10.0.0.2");
        assertThat(AuthController.clientIp(forwarded)).isEqualTo("203.0.113.7");

        MockHttpServletRequest direct = new MockHttpServletRequest();
        direct.setRemoteAddr("127.0.0.1");
        assertThat(AuthController.clientIp(direct)).isEqualTo("127.0.0.1");
    }
}
