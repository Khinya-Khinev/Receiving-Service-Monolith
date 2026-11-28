package com.waregang.receiving_service.receivingprocess.internal.infrastructure.adapters;

import com.waregang.receiving_service.receivingprocess.PutawayReceivingPort;
import com.waregang.receiving_service.receivingprocess.ReceivedContentStructureDto;
import com.waregang.receiving_service.receivingprocess.ReceivedUnitStructureDto;
import com.waregang.receiving_service.receivingprocess.internal.application.ports.ReceivedUnitRepositoryPort;
import com.waregang.receiving_service.receivingprocess.internal.domain.model.ReceivedUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class PutawayReceivingAdapter implements PutawayReceivingPort {

    private final ReceivedUnitRepositoryPort receivedUnitRepository;

    @Override
    @Transactional(readOnly = true)
    public List<ReceivedUnitStructureDto> findRootUnitsByWorkerSessionId(UUID workerSessionId) {
        List<ReceivedUnit> rootUnits = receivedUnitRepository
                .findAllRootUnitsByWorkerSessionId(workerSessionId);
        return rootUnits.stream()
                .map(this::toStructureDto)
                .toList();
    }

    private ReceivedUnitStructureDto toStructureDto(ReceivedUnit unit) {
        List<ReceivedUnitStructureDto> childUnits = unit.getChildUnits() == null ? List.of() :
                unit.getChildUnits().stream()
                        .map(this::toStructureDto)
                        .toList();

        List<ReceivedContentStructureDto> contents = unit.getContents() == null ? List.of() :
                unit.getContents().stream()
                        .map(c -> new ReceivedContentStructureDto(unit.getLpn(), c.getSku(), c.getQuantity()))
                        .toList();

        return new ReceivedUnitStructureDto(
                unit.getLpn(),
                childUnits,
                contents
        );
    }
}
