package com.waregang.receivingservice.testutils.mothers;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import com.waregang.receivingservice.testutils.builders.AdvancedShippingNoticeJpaBuilder;
import com.waregang.receivingservice.testutils.builders.ContentJpaBuilder;
import com.waregang.receivingservice.testutils.builders.HandlingUnitJpaBuilder;

public class AdvancedShippingNoticeJpaMother {

    /** Ожидаемая поставка по умолчанию */
    public static AdvancedShippingNoticeJpa expectedAsn(String warehouseId) {
        return AdvancedShippingNoticeJpaBuilder.anAdvancedShippingNotice()
                .withWarehouseId(warehouseId)
                .withStatus(AdvancedShippingNoticeStatus.EXPECTED)
                .build();
    }

    /** Уведомление, которое уже прибыло на склад */
    public static AdvancedShippingNoticeJpa arrivedAsn(String warehouseId) {
        return AdvancedShippingNoticeJpaBuilder.anAdvancedShippingNotice()
                .withWarehouseId(warehouseId)
                .withStatus(AdvancedShippingNoticeStatus.ARRIVED)
                .asNew(false)
                .build();
    }

    /** Поставка с заполненными грузовыми местами и товарами */
    public static AdvancedShippingNoticeJpa asnWithPalletAndContent(String warehouseId, String lpn, String sku, Long quantity) {
        AdvancedShippingNoticeJpa asn = expectedAsn(warehouseId);

        HandlingUnitJpa pallet = HandlingUnitJpaBuilder.aHandlingUnit()
                .withLpn(lpn)
                .withAsn(asn)
                .withContent(
                        ContentJpaBuilder.aContent()
                                .withSku(sku)
                                .withQuantity(quantity)
                                .build()
                )
                .build();

        asn.addHandlingUnit(pallet);
        return asn;
    }
}
