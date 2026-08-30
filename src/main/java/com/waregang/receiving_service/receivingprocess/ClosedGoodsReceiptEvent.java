package com.waregang.receiving_service.receivingprocess;

import java.util.UUID;

public record ClosedGoodsReceiptEvent(
        UUID receiptId,
        UUID inboundDeliveryId,
        String gateNumber
) {}
