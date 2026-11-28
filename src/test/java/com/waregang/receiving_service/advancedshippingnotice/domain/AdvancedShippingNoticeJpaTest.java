package com.waregang.receiving_service.advancedshippingnotice.domain;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receiving_service.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.AsnErrorCode;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import com.waregang.receiving_service.test_utils.mothers.AdvancedShippingNoticeJpaMother;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdvancedShippingNoticeJpaTest {

    private static final String VALID_WH = "WH-001";
    private static final String WRONG_WH = "WH-777";

    @Test
    void markAsArrived_warehouseMatches_setsStatusToArrived() {
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.expectedAsn(VALID_WH);

        asn.markAsArrived(VALID_WH);

        assertThat(asn.getStatus()).isEqualTo(AdvancedShippingNoticeStatus.ARRIVED);
        assertThat(asn.getArrivalTimeline().getActual()).isNotNull();
    }

    @Test
    void markAsArrived_warehouseMismatch_throwsAppException() {
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.expectedAsn(VALID_WH);

        assertThatThrownBy(() -> asn.markAsArrived(WRONG_WH))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.WAREHOUSE_MISMATCH);
    }

    @Test
    void markAsArrived_statusNotExpected_throwsAppException() {
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.arrivedAsn(VALID_WH);

        assertThatThrownBy(() -> asn.markAsArrived(VALID_WH))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.INVALID_STATE);
    }

    @Test
    void close_statusArrived_setsStatusToClosed() {
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.arrivedAsn(VALID_WH);

        asn.close();

        assertThat(asn.getStatus()).isEqualTo(AdvancedShippingNoticeStatus.CLOSED);
    }

    @Test
    void close_statusNotArrived_throwsAppException() {
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.expectedAsn(VALID_WH);

        assertThatThrownBy(asn::close)
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.INVALID_STATE);
    }

    @Test
    void close_alreadyClosedAsn_throwsAppException() {
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.arrivedAsn(VALID_WH);
        asn.close();

        assertThatThrownBy(asn::close)
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.INVALID_STATE);
    }

    @Test
    void reconstitute_validState_restoresFieldsAndMarksNotNew() {
        UUID id = UUID.randomUUID();
        Instant expected = Instant.parse("2030-01-01T00:00:00Z");
        Instant actual = Instant.parse("2030-01-01T02:00:00Z");

        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpa.reconstitute(
                id, "EXT-99", "ASN-99", VALID_WH, ReceivingMode.ASN_MATCHING,
                AdvancedShippingNoticeStatus.ARRIVED, 3, "Vendor", expected, actual
        );

        assertThat(asn.getId()).isEqualTo(id);
        assertThat(asn.isNew()).isFalse();
        assertThat(asn.getVersion()).isEqualTo(3);
        assertThat(asn.getArrivalTimeline().getExpected()).isEqualTo(expected);
        assertThat(asn.getArrivalTimeline().getActual()).isEqualTo(actual);
    }

    @Test
    void addHandlingUnit_nullUnit_doesNotModifyCollection() {
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.expectedAsn(VALID_WH);

        asn.addHandlingUnit(null);

        assertThat(asn.getHandlingUnits()).isEmpty();
    }

    @Test
    void equals_sameIdAndDifferentId_followsEntityIdentity() {
        UUID id = UUID.randomUUID();
        Instant expected = Instant.parse("2030-01-01T00:00:00Z");
        AdvancedShippingNoticeJpa first = AdvancedShippingNoticeJpa.reconstitute(
                id, "EXT-1", "ASN-1", VALID_WH, ReceivingMode.ASN_MATCHING,
                AdvancedShippingNoticeStatus.EXPECTED, 0, "Vendor", expected, null
        );
        AdvancedShippingNoticeJpa sameId = AdvancedShippingNoticeJpa.reconstitute(
                id, "EXT-2", "ASN-2", VALID_WH, ReceivingMode.ASN_MATCHING,
                AdvancedShippingNoticeStatus.EXPECTED, 0, "Vendor", expected, null
        );
        AdvancedShippingNoticeJpa otherId = AdvancedShippingNoticeJpaMother.expectedAsn(VALID_WH);

        assertThat(first)
                .isEqualTo(sameId)
                .hasSameHashCodeAs(sameId)
                .isNotEqualTo(otherId)
                .isNotEqualTo("not-an-entity");
    }
}
