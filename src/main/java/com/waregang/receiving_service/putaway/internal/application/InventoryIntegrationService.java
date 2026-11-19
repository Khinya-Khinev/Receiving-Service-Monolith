package com.waregang.receiving_service.putaway.internal.application;

import com.waregang.receiving_service.putaway.internal.infrastrusture.ForwardPutAwayRequest;
import com.waregang.receiving_service.receiving_process.PutawayReceivingPort;
import com.waregang.receiving_service.receiving_process.ReceivedUnitStructureDto;
import com.waregang.receiving_service.receiving_process.WorkerSessionClosedEvent;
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

    private final InventoryPutAwayPort putAwayPort;
    private final PutawayReceivingPort putawayReceivingPort;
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
