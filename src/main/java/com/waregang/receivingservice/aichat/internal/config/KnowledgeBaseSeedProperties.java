package com.waregang.receivingservice.aichat.internal.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for dev-profile Markdown regulation seeding into the
 * vector store.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.seed.docs")
public class KnowledgeBaseSeedProperties {

    private boolean enabled = false;
    private boolean reset = false;
    private String directory = "docs/regulation";
    private boolean recursive = false;
}
