package com.waregang.receiving_service.advanced_shipping_notice.domain;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.AdvancedShippingNoticeJpa;
import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.AdvancedShippingNoticeStatus;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.AsnErrorCode;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.test_utils.mothers.AdvancedShippingNoticeJpaMother;
import org.junit.jupiter.api.Test;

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
}
