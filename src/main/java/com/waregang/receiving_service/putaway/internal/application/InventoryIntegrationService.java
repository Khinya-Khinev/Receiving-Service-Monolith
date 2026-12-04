package com.waregang.receiving_service.putaway.internal.application;

import com.waregang.receiving_service.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receiving_service.putaway.internal.adapter.ForwardPutAwayRequest;
import com.waregang.receiving_service.putaway.internal.PutawayReceiptDetailsPort;
import com.waregang.receiving_service.receivingprocess.ReceivedUnitStructureDto;
import com.waregang.receiving_service.receivingprocess.WorkerSessionClosedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.Instant;
import java.util.List;

@RequiredArgsConstructor
@Service
@Slf4j
public class InventoryIntegrationService {

    private final ExternalInventoryPutAwayPort putAwayPort;
    private final PutawayReceiptDetailsPort putawayReceivingPort;
    private final PutAwayMapper putAwayMapper;

    @Transactional
    public void submitForPutAway(WorkerSessionClosedEvent event) {
        List<ReceivedUnitStructureDto> rootUnits = putawayReceivingPort
                .findRootUnitsByWorkerSessionId(event.workerSessionId());

        if (CollectionUtils.isEmpty(rootUnits)) {
            log.warn("[PutAway] No root units found for workerSessionId={}", event.workerSessionId());
            return;
        }

        String occurredOn = Instant.now().toString();

        ForwardPutAwayRequest dto = putAwayMapper.toPutAwayRequestDto(
                rootUnits,
                event.workerSessionId(),
                occurredOn
        );

        putAwayPort.forwardForPutAway(dto);
    }
}
