package com.waregang.receivingservice.user.internal.application;

import com.waregang.receivingservice.idempotency.Idempotent;
import com.waregang.receivingservice.security.Authority;
import com.waregang.receivingservice.security.SecurityServiceAdapter;
import com.waregang.receivingservice.user.internal.infrastructure.UserRepository;
import com.waregang.receivingservice.user.internal.api.dto.RegisterUserRequest;
import com.waregang.receivingservice.user.internal.domain.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

@RequiredArgsConstructor
@Slf4j
@Service
public class UserService {
    private static final List<Authority> WORKER_AUTHORITIES = List.of(Authority.WORKER);
    private static final List<Authority> MANAGER_AUTHORITIES = List.of(Authority.MANAGER, Authority.WORKER);
    private static final List<Authority> ADMIN_AUTHORITIES = List.of(Authority.ADMIN, Authority.MANAGER, Authority.WORKER);

    private final UserRepository userRepository;
    private final SecurityServiceAdapter securityServiceAdapter;

    @Transactional
    @Idempotent
    public void registerWorker(RegisterUserRequest request) {
        log.debug("Registering new worker: {}", request.email());
        registerUser(request, WORKER_AUTHORITIES);
    }

    @Transactional
    @Idempotent
    public void registerManager(RegisterUserRequest request) {
        log.debug("Registering new manager: {}", request.email());
        registerUser(request, MANAGER_AUTHORITIES);
    }


    // for dev environment
    @Transactional
    public boolean registerAdminIfAbsent(String nickname, String email, String warehouseId, String rawPassword) {
        String normalizedEmail = User.normalizeEmail(email);
        if (userRepository.findByEmail(normalizedEmail).isPresent()) {
            return false;
        }
        log.debug("Registering new admin: {}", normalizedEmail);
        registerUser(new RegisterUserRequest(nickname, warehouseId, normalizedEmail, rawPassword), ADMIN_AUTHORITIES);
        return true;
    }

    /**
     * Persists the {@link User} profile and delegates credential creation to {@link SecurityServiceAdapter}.
     * Uses {@code saveAndFlush} so duplicate emails fail immediately on {@code uq_users_email} before BCrypt
     * hashing runs; the resulting {@code DataIntegrityViolationException} is translated by {@code JpaExceptionHandler}.
     */
    private void registerUser(RegisterUserRequest request, Collection<Authority> authorities) {
        User user = User.create(
                request.nickname(),
                request.email()
        );

        userRepository.saveAndFlush(user);

        securityServiceAdapter.registerCredentials(user.getId(), user.getEmail(), request.password(), request.warehouseId(), authorities);
        log.debug("User with authorities {} registered successfully: {}", authorities, user.getEmail());
    }
}
