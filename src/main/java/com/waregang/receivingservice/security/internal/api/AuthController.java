package com.waregang.receivingservice.security.internal.api;

import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.security.configuration.SessionCookieProperties;
import com.waregang.receivingservice.security.internal.api.dto.AuthenticationRequest;
import com.waregang.receivingservice.security.internal.api.dto.LoginResponse;
import com.waregang.receivingservice.security.internal.application.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final SecurityContextRepository securityContextRepository;
    private final CsrfTokenRepository csrfTokenRepository;
    private final SessionCookieProperties sessionCookieProperties;
    private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody AuthenticationRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
    ) {
        UserPrincipal principal = authService.authenticate(request);

        UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                principal,
                null,
                principal.authorities()
        );

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authToken);

        // Mitigate session fixation and rotate CSRF token on privilege change / login.
        if (servletRequest.getSession(false) != null) {
            servletRequest.changeSessionId();
        }
        csrfTokenRepository.saveToken(
                csrfTokenRepository.generateToken(servletRequest),
                servletRequest,
                servletResponse
        );

        securityContextRepository.saveContext(context, servletRequest, servletResponse);

        return ResponseEntity.status(HttpStatus.OK).body(toLoginResponse(principal));
    }

    @GetMapping("/me")
    public ResponseEntity<LoginResponse> me(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(toLoginResponse(principal));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            Authentication authentication,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
    ) {
        logoutHandler.logout(servletRequest, servletResponse, authentication);
        csrfTokenRepository.saveToken(null, servletRequest, servletResponse);

        String contextPath = servletRequest.getContextPath();
        String cookiePath = (contextPath == null || contextPath.isEmpty()) ? "/" : contextPath;
        ResponseCookie expiredSessionCookie = ResponseCookie.from(sessionCookieProperties.name(), "")
                .httpOnly(true)
                .secure(sessionCookieProperties.isSecure())
                .sameSite("Lax")
                .path(cookiePath)
                .maxAge(0)
                .build();
        servletResponse.addHeader(HttpHeaders.SET_COOKIE, expiredSessionCookie.toString());

        return ResponseEntity.noContent().build();
    }

    private LoginResponse toLoginResponse(UserPrincipal principal) {
        return new LoginResponse(
                principal.id(),
                principal.username(),
                principal.warehouseId(),
                principal.authorities().stream()
                        .map(SimpleGrantedAuthority::getAuthority)
                        .toList()
        );
    }
}
