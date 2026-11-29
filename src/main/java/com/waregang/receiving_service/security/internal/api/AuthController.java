package com.waregang.receiving_service.security.internal.api;

import com.waregang.receiving_service.security.UserPrincipal;
import com.waregang.receiving_service.security.internal.api.dto.AuthenticationRequest;
import com.waregang.receiving_service.security.internal.api.dto.LoginResponse;
import com.waregang.receiving_service.security.internal.application.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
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

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @RequestBody AuthenticationRequest request,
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
        securityContextRepository.saveContext(context, servletRequest, servletResponse);

        LoginResponse response = new LoginResponse(
                principal.id(),
                principal.username(),
                principal.warehouseId(),
                principal.authorities().stream()
                        .map(SimpleGrantedAuthority::getAuthority)
                        .toList()
        );

        return ResponseEntity.status(HttpStatus.OK).body(response);
    }
}
