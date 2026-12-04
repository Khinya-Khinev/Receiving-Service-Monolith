package com.waregang.receiving_service.putaway.internal.adapter;

import com.waregang.receiving_service.putaway.internal.PutawayReceiptDetailsPort;
import com.waregang.receiving_service.receivingprocess.ReceivedUnitStructureDto;
import com.waregang.receiving_service.receivingprocess.ReceivingProcessQueryApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class PutawayReceivingAdapter implements PutawayReceiptDetailsPort {

    private final ReceivingProcessQueryApi receivingProcessQueryApi;

    @Override
    public List<ReceivedUnitStructureDto> findRootUnitsByWorkerSessionId(UUID workerSessionId) {
        return receivingProcessQueryApi.findRootUnitsByWorkerSessionId(workerSessionId);
    }
}
