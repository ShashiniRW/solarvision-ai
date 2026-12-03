package com.solarvision.backend.user;

import com.solarvision.backend.common.exception.InvalidCredentialsException;
import com.solarvision.backend.security.LoginAttemptLimiter;
import com.solarvision.backend.user.dto.LoginRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Sign-in. Public sign-up was removed on purpose: in a company system, accounts are created
 * by an administrator (POST /api/admin/users), never by strangers.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;
    private final LoginAttemptLimiter loginAttemptLimiter;

    public AuthController(UserService userService, LoginAttemptLimiter loginAttemptLimiter) {
        this.userService = userService;
        this.loginAttemptLimiter = loginAttemptLimiter;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request,
                                   HttpServletRequest httpRequest) {
        String email = request.getEmail();
        String ip = clientIp(httpRequest);

        // too many recent failures: refuse before even checking the password (429)
        loginAttemptLimiter.checkAllowed(email, ip);

        try {
            String token = userService.login(email, request.getPassword());
            loginAttemptLimiter.recordSuccess(email, ip);
            return ResponseEntity.ok(new LoginResponse(token));
        } catch (InvalidCredentialsException ex) {
            loginAttemptLimiter.recordFailure(email, ip);
            throw ex;
        }
    }

    /**
     * The visitor's IP. Requests arrive through Caddy and the Next.js server, so the real address
     * is the first entry of X-Forwarded-For (Caddy replaces any value a visitor sends itself).
     * The backend is not reachable from the internet, so only our own frontend can set this header.
     */
    static String clientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private record LoginResponse(String token) {}
}
