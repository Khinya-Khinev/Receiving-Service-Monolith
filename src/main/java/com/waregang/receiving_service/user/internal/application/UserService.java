package com.waregang.receiving_service.user.internal.application;

import com.waregang.receiving_service.common.internal.infrastructure.DatabaseExceptionTranslator;
import com.waregang.receiving_service.security.Authority;
import com.waregang.receiving_service.security.SecurityServiceAdapter;
import com.waregang.receiving_service.user.internal.infrastructure.UserRepository;
import com.waregang.receiving_service.user.internal.api.dto.RegisterUserRequest;
import com.waregang.receiving_service.user.internal.domain.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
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
    private final DatabaseExceptionTranslator databaseExceptionTranslator;

    @Transactional
    public void registerWorker(RegisterUserRequest request) {
        log.debug("Registering new worker: {}", request.email());
        registerUser(request, WORKER_AUTHORITIES);
    }

    @Transactional
    public void registerManager(RegisterUserRequest request) {
        log.debug("Registering new manager: {}", request.email());
        registerUser(request, MANAGER_AUTHORITIES);
    }


    // for dev environment
    @Transactional
    public boolean registerAdminIfAbsent(String nickname, String email, String warehouseId, String rawPassword) {
        if (userRepository.findByEmail(email).isPresent()) {
            return false;
        }
        log.debug("Registering new admin: {}", email);
        registerUser(new RegisterUserRequest(nickname, warehouseId, email, rawPassword), ADMIN_AUTHORITIES);
        return true;
    }

    private void registerUser(RegisterUserRequest request, Collection<Authority> authorities) {
        User user = User.create(
                request.nickname(),
                request.email()
        );

        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            log.debug("Failed to register user with authorities {}: {}. Data integrity violation.", authorities, request.email());
            throw databaseExceptionTranslator.translate(e);
        }

        securityServiceAdapter.registerCredentials(request.email(), request.password(), request.warehouseId(), authorities);
        log.debug("User with authorities {} registered successfully: {}", authorities, user.getEmail());
    }
}
