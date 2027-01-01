package com.waregang.receivingservice.idempotency.internal.web;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

@Component
@RequestScope
public class IdempotencyContext {

    @Getter
    private boolean active;
    private @Nullable String userId;
    private @Nullable String key;

    public void markActive() {
        this.active = true;
    }

    public void set(String userId, String key) {
        this.active = true;
        this.userId = userId;
        this.key = key;
    }

    public @Nullable String userId() {
        return userId;
    }

    public @Nullable String key() {
        return key;
    }
}
