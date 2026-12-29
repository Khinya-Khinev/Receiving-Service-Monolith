package com.waregang.receivingservice.security.internal.application;

import com.waregang.receivingservice.security.internal.domain.CredentialsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Slf4j
@RequiredArgsConstructor
@Service
public class CredentialsUserDetailsService implements UserDetailsService {
    private final CredentialsRepository credentialsRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(@NonNull String email) throws UsernameNotFoundException {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        log.debug("Loading credentials by email: {}", normalizedEmail);
        return credentialsRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> {
                    log.debug("Credentials not found with email: {}", normalizedEmail);
                    return new UsernameNotFoundException("Credentials not found with email: " + normalizedEmail);
                });
    }
}
