package com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.dto;

public record LpnInAsnResponse(
        String lpn,
        boolean isInAsn
) {}
