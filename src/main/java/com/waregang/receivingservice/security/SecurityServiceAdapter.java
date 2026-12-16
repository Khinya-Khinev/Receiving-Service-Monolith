package com.waregang.receivingservice.security;

import com.waregang.receivingservice.security.internal.domain.Credentials;
import com.waregang.receivingservice.security.internal.domain.CredentialsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;

@Slf4j
@RequiredArgsConstructor
@Service
public class SecurityServiceAdapter {
    private final CredentialsRepository credentialsRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public void registerCredentials(String email, String rawPassword, String warehouseId, Collection<Authority> authorities) {
        log.debug("Registering credentials for email: {}", email);
        String encodedPassword = passwordEncoder.encode(rawPassword);
        Credentials credentials = Credentials.register(email, encodedPassword, warehouseId, authorities);

        credentialsRepository.save(credentials);
        log.debug("Credentials registered successfully for email: {}", email);
    }
}
