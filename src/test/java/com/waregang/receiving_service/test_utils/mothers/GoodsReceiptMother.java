package com.waregang.receiving_service.test_utils.mothers;

import com.waregang.receiving_service.receivingprocess.internal.domain.model.GoodsReceipt;
import com.waregang.receiving_service.receivingprocess.internal.domain.model.GoodsReceiptStatus;
import com.waregang.receiving_service.test_utils.builders.GoodsReceiptBuilder;

import java.util.UUID;

public class GoodsReceiptMother {

    /** Открытый документ приемки для заданной поставки */
    public static GoodsReceipt openReceipt(UUID asnId, UUID managerId) {
        return GoodsReceiptBuilder.aGoodsReceipt()
                .withAsnId(asnId)
                .withManagerId(managerId)
                .withStatus(GoodsReceiptStatus.OPEN)
                .build();
    }

    /** Закрытый документ приемки */
    public static GoodsReceipt closedReceipt(UUID asnId) {
        return GoodsReceiptBuilder.aGoodsReceipt()
                .withAsnId(asnId)
                .withStatus(GoodsReceiptStatus.CLOSED)
                .build();
    }
}
