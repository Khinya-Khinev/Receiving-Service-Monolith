package com.waregang.receivingservice.security;

import com.waregang.receivingservice.common.IdGenerator;
import com.waregang.receivingservice.security.internal.domain.Credentials;
import com.waregang.receivingservice.security.internal.domain.CredentialsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

import java.util.Collection;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@Service
public class SecurityServiceAdapter {
    private final CredentialsRepository credentialsRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public void registerCredentials(String email, String rawPassword, String warehouseId, Collection<Authority> authorities) {
        doRegisterCredentials(IdGenerator.generate(), email, rawPassword, warehouseId, authorities);
    }

    @Transactional
    public void registerCredentials(UUID userId, String email, String rawPassword, String warehouseId, Collection<Authority> authorities) {
        doRegisterCredentials(userId, email, rawPassword, warehouseId, authorities);
    }

    private void doRegisterCredentials(UUID userId, String email, String rawPassword, String warehouseId, Collection<Authority> authorities) {
        Assert.notNull(userId, "userId must not be null");
        Assert.hasText(email, "email must not be blank");
        Assert.hasText(rawPassword, "rawPassword must not be blank");
        Assert.hasText(warehouseId, "warehouseId must not be blank");
        Assert.notEmpty(authorities, "authorities must not be empty");

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        log.debug("Registering credentials for email: {}", normalizedEmail);
        String encodedPassword = passwordEncoder.encode(rawPassword);
        Credentials credentials = Credentials.register(userId, normalizedEmail, encodedPassword, warehouseId, authorities);

        credentialsRepository.save(credentials);
        log.debug("Credentials registered successfully for email: {}", normalizedEmail);
    }
}
