package com.waregang.receiving_service.test_utils.mothers;

import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receiving_service.test_utils.builders.GoodsReceiptBuilder;

import java.util.UUID;

public class GoodsReceiptMother {

    /** Открытый документ приемки для заданной поставки */
    public static GoodsReceiptJpa openReceipt(UUID asnId, UUID managerId) {
        return GoodsReceiptBuilder.aGoodsReceipt()
                .withInboundDeliveryId(inboundDeliveryId)
                .withManagerId(managerId)
                .withStatus(GoodsReceiptStatus.OPEN)
                .build();
    }

    /** Закрытый документ приемки */
    public static GoodsReceiptJpa closedReceipt(UUID asnId) {
        return GoodsReceiptBuilder.aGoodsReceipt()
                .withInboundDeliveryId(inboundDeliveryId)
                .withStatus(GoodsReceiptStatus.CLOSED)
                .build();
    }
}
