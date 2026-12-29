package com.waregang.receivingservice.security.configuration;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.waregang.receivingservice.security.UserPrincipal;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.security.jackson.SecurityJacksonModules;
import tools.jackson.databind.DefaultTyping;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;

@Configuration
public class RedisSessionConfig {

    @Bean
    public RedisSerializer<Object> springSessionDefaultRedisSerializer() {
        BasicPolymorphicTypeValidator.Builder typeValidatorBuilder = BasicPolymorphicTypeValidator.builder()
                .allowIfBaseType(UserPrincipal.class)
                .allowIfSubType(UserPrincipal.class)
                .allowIfSubType("java.util.ImmutableCollections")
                .allowIfSubType("java.util.Collections$");

        JsonMapper sessionMapper = JsonMapper.builder()
                .addModules(SecurityJacksonModules.getModules(getClass().getClassLoader(), typeValidatorBuilder))
                .addMixIn(UserPrincipal.class, UserPrincipalMixin.class)
                .activateDefaultTyping(typeValidatorBuilder.build(), DefaultTyping.NON_FINAL)
                .build();

        return new GenericJacksonJsonRedisSerializer(sessionMapper);
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS, property = "@class")
    private interface UserPrincipalMixin {
    }
}