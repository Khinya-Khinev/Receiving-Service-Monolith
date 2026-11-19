package com.waregang.receiving_service.user.internal.application;

import com.waregang.receiving_service.common.internal.infrastructure.DatabaseExceptionTranslator;
import com.waregang.receiving_service.security.internal.api.dto.RegisterUserRequest;
import com.waregang.receiving_service.user.internal.domain.User;
import com.waregang.receiving_service.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@SuppressWarnings("NullableProblems")
@RequiredArgsConstructor
@Slf4j
@Service
public class UserService implements UserDetailsService {
    private final UserRepository userRepository;

    private final PasswordEncoder passwordEncoder;

    private final DatabaseExceptionTranslator databaseExceptionTranslator;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(@NonNull String email) throws UsernameNotFoundException {
        log.debug("Loading user by username: {}", email);
        return userRepository.findByEmail(email)
                .orElseThrow(() -> {
                    log.debug("User not found with email: {}", email);
                    return new UsernameNotFoundException("User is not found with email: " + email);
                });
    }

    @Transactional
    public void registerWorker(RegisterUserRequest request) {
        log.debug("Registering new worker: {}", request.email());

        String encodedPassword = passwordEncoder.encode(request.password());

        User user = User.createWorker(
                request.nickname(),
                request.email(),
                request.warehouseId(),
                encodedPassword
        );

        try {
            userRepository.saveAndFlush(user);
            log.debug("Worker registered successfully: {}", user.getEmail());
        } catch (DataIntegrityViolationException e) {
            log.debug("Failed to register worker: {}. Data integrity violation.", request.email());
            throw databaseExceptionTranslator.translate(e);
        }
    }

    @Transactional
    public void registerManager(RegisterUserRequest request) {
        log.debug("Registering new manager: {}", request.email());
        String encodedPassword = passwordEncoder.encode(request.password());

        User user = User.createManager(
                request.nickname(),
                request.email(),
                request.warehouseId(),
                encodedPassword
        );

        try {
            userRepository.saveAndFlush(user);
            log.debug("Manager registered successfully: {}", user.getEmail());
        } catch (DataIntegrityViolationException e) {
            log.debug("Failed to register manager: {}. Data integrity violation.", request.email());
            throw databaseExceptionTranslator.translate(e);
        }
    }
}
