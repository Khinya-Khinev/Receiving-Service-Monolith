package com.waregang.receivingservice.testutils.mothers;

import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receivingservice.testutils.builders.GoodsReceiptBuilder;

import java.util.UUID;

public class GoodsReceiptMother {

    /** Открытый документ приемки для заданной поставки */
    public static GoodsReceiptJpa openReceipt(UUID asnId, UUID managerId) {
        return GoodsReceiptBuilder.aGoodsReceipt()
                .withAsnId(asnId)
                .withManagerId(managerId)
                .withStatus(GoodsReceiptStatus.OPEN)
                .build();
    }

    /** Закрытый документ приемки */
    public static GoodsReceiptJpa closedReceipt(UUID asnId) {
        return GoodsReceiptBuilder.aGoodsReceipt()
                .withAsnId(asnId)
                .withStatus(GoodsReceiptStatus.CLOSED)
                .build();
    }
}
