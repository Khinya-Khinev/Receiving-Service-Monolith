package com.waregang.receivingservice.common.utils;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.ValidationErrorCode;
import lombok.experimental.UtilityClass;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Encodes and validates opaque Base64URL keyset pagination cursors bound to active sort and filter parameters.
 */
@UtilityClass
public class CursorCodec {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    public record DecodedCursor(
            List<Comparable<?>> values,
            UUID id
    ) {}

    private record CursorPayload(
            String sort,
            String filterHash,
            List<String> values,
            UUID id
    ) {}

    public static String encode(Sort effectiveSort, String filterHash, List<?> rawValues, UUID id) {
        List<Sort.Order> orders = effectiveSort.toList();
        if (rawValues.size() != orders.size()) {
            throw new IllegalArgumentException("Cursor value count does not match sort order count");
        }
        List<String> encodedValues = new ArrayList<>(rawValues.size());
        for (Object value : rawValues) {
            encodedValues.add(value == null ? null : encodeValue(value));
        }
        CursorPayload payload = new CursorPayload(canonicalSort(effectiveSort), filterHash, encodedValues, id);
        byte[] jsonBytes = JSON_MAPPER.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8);
        return ENCODER.encodeToString(jsonBytes);
    }

    public static @Nullable DecodedCursor decode(
            @Nullable String token,
            Sort effectiveSort,
            String expectedFilterHash,
            Map<String, Function<String, Comparable<?>>> valueParsers
    ) {
        if (token == null) {
            return null;
        }
        if (token.isBlank()) {
            throw invalidCursor();
        }
        try {
            byte[] decodedBytes = DECODER.decode(token);
            CursorPayload payload = JSON_MAPPER.readValue(
                    new String(decodedBytes, StandardCharsets.UTF_8),
                    CursorPayload.class
            );
            if (payload == null
                    || payload.id() == null
                    || payload.sort() == null
                    || payload.filterHash() == null
                    || payload.values() == null) {
                throw invalidCursor();
            }
            if (!payload.sort().equals(canonicalSort(effectiveSort))
                    || !payload.filterHash().equals(expectedFilterHash)) {
                throw invalidCursor();
            }
            List<Sort.Order> orders = effectiveSort.toList();
            if (payload.values().size() != orders.size()) {
                throw invalidCursor();
            }
            List<Comparable<?>> parsedValues = new ArrayList<>(orders.size());
            for (int i = 0; i < orders.size(); i++) {
                String property = orders.get(i).getProperty();
                String rawValue = payload.values().get(i);
                Function<String, Comparable<?>> parser = valueParsers.get(property);
                if (parser == null) {
                    throw invalidCursor();
                }
                parsedValues.add(rawValue == null ? null : parser.apply(rawValue));
            }
            return new DecodedCursor(Collections.unmodifiableList(parsedValues), payload.id());
        } catch (AppException e) {
            throw e;
        } catch (IllegalArgumentException | JacksonException | DateTimeParseException _) {
            throw invalidCursor();
        }
    }

    public static String filterHash(Object... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (Object part : parts) {
                if (part == null) {
                    digest.update((byte) 0);
                } else {
                    digest.update((byte) 1);
                    String normalized = part instanceof Enum<?> e ? e.name() : part.toString();
                    byte[] bytes = normalized.getBytes(StandardCharsets.UTF_8);
                    digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
                    digest.update(bytes);
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    public static String canonicalSort(Sort sort) {
        return sort.stream()
                .map(order -> order.getProperty()
                        + ":" + order.getDirection().name()
                        + (order.isIgnoreCase() ? ":IC" : "")
                        + (order.getNullHandling() == Sort.NullHandling.NATIVE ? "" : ":" + order.getNullHandling().name()))
                .collect(Collectors.joining(","));
    }

    private static String encodeValue(Object value) {
        if (value instanceof Enum<?> e) {
            return e.name();
        }
        return value.toString();
    }

    private static AppException invalidCursor() {
        return AppException.of(ValidationErrorCode.INVALID_CURSOR)
                .with("cursor", "Pagination cursor is invalid or does not match the current query");
    }
}
