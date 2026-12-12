package com.waregang.receivingservice.receivingprocess;

import com.waregang.receivingservice.receivingprocess.dto.ReceivedTotalsDto;

import java.util.UUID;

public interface ReceivingTotalsApi {
    ReceivedTotalsDto findReceivedTotalsByAsnId(UUID asnId);
}
