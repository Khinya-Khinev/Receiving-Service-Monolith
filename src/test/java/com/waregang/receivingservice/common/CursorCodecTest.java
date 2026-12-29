package com.waregang.receivingservice.common;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.common.utils.CursorCodec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Sort;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CursorCodecTest {

    private static final Sort SORT = Sort.by(
            Sort.Order.desc("arrivalTimeline.expected"),
            Sort.Order.asc("status"),
            Sort.Order.desc("id")
    );
    private static final String FILTER_HASH = CursorCodec.filterHash("asn-search", "WH-001", "acme%");
    private static final Map<String, Function<String, Comparable<?>>> PARSERS = Map.of(
            "arrivalTimeline.expected", Instant::parse,
            "status", ReceivingMode::valueOf,
            "id", UUID::fromString
    );

    @Test
    void encodeDecode_matchingSortAndFilterHash_roundTripsTypedValues() {
        Instant expectedAt = Instant.parse("2030-01-15T10:15:30.123456Z");
        UUID id = UUID.fromString("01948000-0000-7000-8000-000000000001");

        String token = CursorCodec.encode(
                SORT,
                FILTER_HASH,
                List.of(expectedAt, ReceivingMode.ASN_MATCHING, id),
                id
        );
        CursorCodec.DecodedCursor decoded = CursorCodec.decode(token, SORT, FILTER_HASH, PARSERS);

        assertThat(decoded).isNotNull();
        assertThat(decoded.id()).isEqualTo(id);
        assertThat(decoded.values()).containsExactly(expectedAt, ReceivingMode.ASN_MATCHING, id);
    }

    @Test
    void decode_nullToken_returnsNull() {
        assertThat(CursorCodec.decode(null, SORT, FILTER_HASH, PARSERS)).isNull();
    }

    @Test
    void decode_blankOrMalformedToken_throwsInvalidCursor() {
        assertThatThrownBy(() -> CursorCodec.decode("   ", SORT, FILTER_HASH, PARSERS))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ValidationErrorCode.INVALID_CURSOR);

        assertThatThrownBy(() -> CursorCodec.decode("not-valid-base64!!!", SORT, FILTER_HASH, PARSERS))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ValidationErrorCode.INVALID_CURSOR);

        String nonJsonToken = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{bad-json".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> CursorCodec.decode(nonJsonToken, SORT, FILTER_HASH, PARSERS))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ValidationErrorCode.INVALID_CURSOR);
    }

    @Test
    void decode_differentSortOrFilterHash_throwsInvalidCursor() {
        Instant expectedAt = Instant.parse("2030-01-15T10:15:30Z");
        UUID id = UUID.randomUUID();
        String token = CursorCodec.encode(
                SORT,
                FILTER_HASH,
                List.of(expectedAt, ReceivingMode.ASN_MATCHING, id),
                id
        );

        Sort changedDirection = Sort.by(
                Sort.Order.asc("arrivalTimeline.expected"),
                Sort.Order.asc("status"),
                Sort.Order.asc("id")
        );
        assertThatThrownBy(() -> CursorCodec.decode(token, changedDirection, FILTER_HASH, PARSERS))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ValidationErrorCode.INVALID_CURSOR);

        String otherFilterHash = CursorCodec.filterHash("asn-search", "WH-001", "other%");
        assertThatThrownBy(() -> CursorCodec.decode(token, SORT, otherFilterHash, PARSERS))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ValidationErrorCode.INVALID_CURSOR);
    }

    @Test
    void decode_corruptedTypedValueInPayload_throwsInvalidCursor() {
        Sort idOnly = Sort.by(Sort.Order.desc("id"));
        UUID id = UUID.randomUUID();
        String payload = "{\"sort\":\"id:DESC\",\"filterHash\":\"" + FILTER_HASH + "\",\"values\":[\"not-a-uuid\"],\"id\":\"" + id + "\"}";
        String token = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> CursorCodec.decode(token, idOnly, FILTER_HASH, PARSERS))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ValidationErrorCode.INVALID_CURSOR);
    }

    @Test
    void filterHash_distinguishesEmptyVsNullAndPartBoundaries() {
        String h1 = CursorCodec.filterHash("a|b", "c");
        String h2 = CursorCodec.filterHash("a", "b|c");
        String h3 = CursorCodec.filterHash(null, "a");
        String h4 = CursorCodec.filterHash("", "a");

        assertThat(h1).isNotEqualTo(h2);
        assertThat(h3).isNotEqualTo(h4);
    }

    @Test
    void encode_valueCountMismatch_throwsIllegalArgument() {
        UUID id = UUID.randomUUID();
        List<Object> wrongCount = List.of(id);

        assertThatThrownBy(() -> CursorCodec.encode(SORT, FILTER_HASH, wrongCount, id))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void encodeDecode_nullValueForNullableColumn_roundTripsNull() {
        UUID id = UUID.randomUUID();
        List<Object> withNull = Arrays.asList(null, ReceivingMode.ASN_MATCHING, id);

        String token = CursorCodec.encode(SORT, FILTER_HASH, withNull, id);
        CursorCodec.DecodedCursor decoded = CursorCodec.decode(token, SORT, FILTER_HASH, PARSERS);

        assertThat(decoded).isNotNull();
        assertThat(decoded.values()).containsExactly(null, ReceivingMode.ASN_MATCHING, id);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "null",
            "{\"sort\":\"id:DESC\",\"filterHash\":\"fh\",\"values\":[\"01948000-0000-7000-8000-000000000001\"]}",
            "{\"filterHash\":\"fh\",\"values\":[\"01948000-0000-7000-8000-000000000001\"],\"id\":\"01948000-0000-7000-8000-000000000001\"}",
            "{\"sort\":\"id:DESC\",\"values\":[\"01948000-0000-7000-8000-000000000001\"],\"id\":\"01948000-0000-7000-8000-000000000001\"}",
            "{\"sort\":\"id:DESC\",\"filterHash\":\"fh\",\"id\":\"01948000-0000-7000-8000-000000000001\"}",
            "{\"sort\":\"id:DESC\",\"filterHash\":\"fh\",\"values\":[],\"id\":\"01948000-0000-7000-8000-000000000001\"}"
    })
    void decode_invalidPayloadStructure_throwsInvalidCursor(String json) {
        Sort idOnly = Sort.by(Sort.Order.desc("id"));
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> CursorCodec.decode(token, idOnly, "fh", PARSERS))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ValidationErrorCode.INVALID_CURSOR);
    }

    @Test
    void decode_missingParserForSortProperty_throwsInvalidCursor() {
        Sort unknownProp = Sort.by(Sort.Order.asc("unknownField"));
        UUID id = UUID.randomUUID();
        String token = CursorCodec.encode(unknownProp, FILTER_HASH, List.of("v"), id);

        assertThatThrownBy(() -> CursorCodec.decode(token, unknownProp, FILTER_HASH, PARSERS))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ValidationErrorCode.INVALID_CURSOR);
    }
}
