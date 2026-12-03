package com.solarvision.backend.security;

import com.solarvision.backend.user.Role;
import com.solarvision.backend.user.User;
import com.solarvision.backend.user.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;

    public JwtAuthenticationFilter(JwtUtil jwtUtil, UserRepository userRepository) {
        this.jwtUtil = jwtUtil;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        Optional<User> user = findActiveUser(request);

        if (user.isPresent()) {
            // A user with a temporary password (set by an administrator) must choose their own
            // password first. Until then, only "who am I" and "change my password" are allowed.
            // The frontend already redirects them, but the API must enforce it too.
            if (user.get().isMustChangePassword() && !isAllowedBeforePasswordChange(request)) {
                writePasswordChangeRequired(response);
                return; // stop here: the request never reaches a controller
            }

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(user.get().getEmail(), null,
                            buildAuthorities(user.get()));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        filterChain.doFilter(request, response);
    }

    /** The user behind a valid "Bearer" token, if the account exists and is active. */
    private Optional<User> findActiveUser(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return Optional.empty();
        }

        String token = authHeader.substring(7);
        if (!jwtUtil.validateToken(token)) {
            return Optional.empty();
        }

        return userRepository.findByEmail(jwtUtil.getEmailFromToken(token))
                // a deactivated account loses access at once, even with a valid token
                .filter(User::isActive);
    }

    private boolean isAllowedBeforePasswordChange(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        return (HttpMethod.GET.matches(method) && path.equals("/api/account"))
                || (HttpMethod.POST.matches(method) && path.equals("/api/account/password"));
    }

    private void writePasswordChangeRequired(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        // the same JSON shape as the rest of the API's errors, plus a code the frontend can check
        String body = "{"
                + "\"timestamp\":\"" + LocalDateTime.now() + "\","
                + "\"status\":403,"
                + "\"error\":\"Forbidden\","
                + "\"code\":\"PASSWORD_CHANGE_REQUIRED\","
                + "\"message\":\"Please change your temporary password before continuing\""
                + "}";

        response.getWriter().write(body);
    }

    private List<GrantedAuthority> buildAuthorities(User user) {
        return user.getRoles().stream()
                .map(Role::getName)
                .map(roleName -> "ROLE_" + roleName)
                .map(SimpleGrantedAuthority::new)
                .map(GrantedAuthority.class::cast)
                .toList();
    }
}
