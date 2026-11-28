package com.waregang.receiving_service.security.internal.application;

import com.waregang.receiving_service.security.internal.domain.CredentialsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
@Service
public class CredentialsUserDetailsService implements UserDetailsService {
    private final CredentialsRepository credentialsRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(@NonNull String email) throws UsernameNotFoundException {
        log.debug("Loading credentials by email: {}", email);
        return credentialsRepository.findByEmail(email)
                .orElseThrow(() -> {
                    log.debug("Credentials not found with email: {}", email);
                    return new UsernameNotFoundException("Credentials not found with email: " + email);
                });
    }
}
