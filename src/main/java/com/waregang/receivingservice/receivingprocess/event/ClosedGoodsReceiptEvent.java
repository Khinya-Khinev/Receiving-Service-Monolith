package com.waregang.receivingservice.receivingprocess.event;

import java.util.UUID;

public record ClosedGoodsReceiptEvent(
        UUID receiptId,
        UUID asnId,
        String gateNumber
) {}
