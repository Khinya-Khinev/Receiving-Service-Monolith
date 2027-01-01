package com.waregang.receivingservice.common;

import com.khinya.exceptionhandling.application.ErrorCode;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AsnErrorCode;
import com.waregang.receivingservice.aichat.internal.domain.AiChatErrorCode;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseErrorCode;
import com.waregang.receivingservice.common.fileutils.FileErrorCode;
import com.waregang.receivingservice.receivingprocess.internal.domain.ReceivingErrorCode;
import com.waregang.receivingservice.security.internal.domain.SecurityErrorCode;
import com.waregang.receivingservice.user.internal.domain.UserErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class LocalizationMessagesTest {

    @Test
    void messagesBundles_haveExactKeyParityAndNonBlankValues() throws IOException {
        Properties en = loadUtf8Properties("messages.properties");
        Properties ru = loadUtf8Properties("messages_ru.properties");

        assertThat(ru.stringPropertyNames()).containsExactlyInAnyOrderElementsOf(en.stringPropertyNames());
        en.stringPropertyNames().forEach(key -> {
            assertThat(en.getProperty(key)).as("en key '%s'", key).isNotBlank();
            assertThat(ru.getProperty(key)).as("ru key '%s'", key).isNotBlank();
        });
    }

    @Test
    void messagesBundles_coverEveryDomainErrorCode() throws IOException {
        Properties en = loadUtf8Properties("messages.properties");
        Properties ru = loadUtf8Properties("messages_ru.properties");
        Set<String> enKeys = en.stringPropertyNames();
        Set<String> ruKeys = ru.stringPropertyNames();

        Stream<ErrorCode> allErrorCodes = Stream.of(
                        AsnErrorCode.values(),
                        AiChatErrorCode.values(),
                        ValidationErrorCode.values(),
                        DatabaseErrorCode.values(),
                        FileErrorCode.values(),
                        ReceivingErrorCode.values(),
                        SecurityErrorCode.values(),
                        UserErrorCode.values()
                )
                .flatMap(Arrays::stream);

        allErrorCodes.map(ErrorCode::getCode).forEach(code -> {
            assertThat(enKeys).as("messages.properties missing code '%s'", code).contains(code);
            assertThat(ruKeys).as("messages_ru.properties missing code '%s'", code).contains(code);
        });
    }

    @Test
    void messageSource_resolvesEnglishAndRussianUtf8Messages() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messageSource.setFallbackToSystemLocale(false);

        assertThat(messageSource.getMessage("goods-receipt.not-found", null, Locale.ENGLISH))
                .isEqualTo("Goods receipt not found");
        assertThat(messageSource.getMessage("goods-receipt.not-found", null, Locale.of("ru")))
                .isEqualTo("Приёмка не найдена");
        assertThat(messageSource.getMessage("idempotency.already-processed", null, Locale.ENGLISH))
                .isEqualTo("Operation already processed");
        assertThat(messageSource.getMessage("idempotency.already-processed", null, Locale.of("ru")))
                .isEqualTo("Операция уже обработана");
        assertThat(messageSource.getMessage("goods-receipt.not-found", null, Locale.FRENCH))
                .isEqualTo("Goods receipt not found");
    }

    private static Properties loadUtf8Properties(String resourceName) throws IOException {
        Properties props = new Properties();
        try (var stream = Objects.requireNonNull(
                LocalizationMessagesTest.class.getClassLoader().getResourceAsStream(resourceName),
                "Missing classpath resource: " + resourceName
        ); var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            props.load(reader);
        }
        return props;
    }
}
