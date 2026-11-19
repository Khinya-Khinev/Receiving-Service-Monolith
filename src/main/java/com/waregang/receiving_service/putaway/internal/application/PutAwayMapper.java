package com.waregang.receiving_service.putaway.internal.application;

import com.waregang.receiving_service.putaway.ReceivedContentDto;
import com.waregang.receiving_service.putaway.ReceivedUnitDto;
import com.waregang.receiving_service.putaway.internal.infrastrusture.ForwardPutAwayRequest;
import com.waregang.receiving_service.receiving_process.ReceivedContentStructureDto;
import com.waregang.receiving_service.receiving_process.ReceivedUnitStructureDto;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class PutAwayMapper {

    public ForwardPutAwayRequest toPutAwayRequestDto(
            List<ReceivedUnitStructureDto> rootUnits,
            UUID workerSessionId,
            String occurredOn
    ) {
        List<ReceivedUnitDto> rootUnitDtos = rootUnits.stream()
                .map(this::toReceivedUnitDto)
                .collect(Collectors.toList());

        return new ForwardPutAwayRequest(
                workerSessionId,
                occurredOn,
                rootUnitDtos);
    }

    private ReceivedUnitDto toReceivedUnitDto(ReceivedUnitStructureDto unit) {
        List<ReceivedUnitDto> childUnitDtos = unit.childUnits().stream()
                .map(this::toReceivedUnitDto)
                .collect(Collectors.toList());

        List<ReceivedContentDto> contentDtos = unit.contents().stream()
                .map(this::toReceivedContentDto)
                .collect(Collectors.toList());

        return new ReceivedUnitDto(
                unit.lpn(),
                childUnitDtos,
                contentDtos
        );
    }

    private ReceivedContentDto toReceivedContentDto(ReceivedContentStructureDto content) {
        return new ReceivedContentDto(
                content.containerLpn(),
                content.sku(),
                content.quantity()
        );
    }
}
