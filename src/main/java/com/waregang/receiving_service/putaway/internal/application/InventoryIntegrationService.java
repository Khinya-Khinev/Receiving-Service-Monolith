package com.waregang.receiving_service.putaway.internal.application;

import com.waregang.receiving_service.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receiving_service.putaway.internal.adapter.ForwardPutAwayRequest;
import com.waregang.receiving_service.receivingprocess.dto.ReceivedUnitStructureDto;
import com.waregang.receiving_service.receivingprocess.ReceivingQueryApi;
import com.waregang.receiving_service.receivingprocess.event.WorkerSessionClosedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@RequiredArgsConstructor
@Service
@Slf4j
public class InventoryIntegrationService {

    private final ExternalInventoryPutAwayPort putAwayPort;
    private final ReceivingQueryApi receivingQueryApi;
    private final PutAwayMapper putAwayMapper;

    @Transactional
    public void submitForPutAway(WorkerSessionClosedEvent event) {
        List<ReceivedUnitStructureDto> rootUnits = receivingQueryApi
                .findRootUnitsByWorkerSessionId(event.workerSessionId());

        String occurredOn = Instant.now().toString();

        ForwardPutAwayRequest dto = putAwayMapper.toPutAwayRequestDto(
                rootUnits,
                event.workerSessionId(),
                occurredOn
        );

        putAwayPort.forwardForPutAway(dto);
    }
}
