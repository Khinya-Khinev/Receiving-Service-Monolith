package com.waregang.receiving_service.user.internal.api;

import com.waregang.receiving_service.user.internal.api.dto.RegisterUserRequest;
import com.waregang.receiving_service.user.internal.application.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserService userService;

    @PreAuthorize("hasAuthority('ADMIN')")
    @PostMapping("/managers")
    public ResponseEntity<Void> registerManager(
            @Valid @RequestBody RegisterUserRequest request
    ) {
        userService.registerManager(request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PreAuthorize("hasAuthority('ADMIN')")
    @PostMapping("/workers")
    public ResponseEntity<Void> registerWorker(
            @Valid @RequestBody RegisterUserRequest request
    ) {
        userService.registerWorker(request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }
}
