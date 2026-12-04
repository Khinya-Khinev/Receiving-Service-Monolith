package com.waregang.receiving_service.receivingprocess.internal.adapter.web.goodsreceipt.dto;

import org.jspecify.annotations.Nullable;

public record ReceivedUnitDto(
        String type,
        String lpn,
        @Nullable String parentLpn
) {}
