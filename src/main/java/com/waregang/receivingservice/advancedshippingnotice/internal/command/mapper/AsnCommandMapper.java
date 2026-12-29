package com.waregang.receivingservice.advancedshippingnotice.internal.command.mapper;

import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateAsnCommand;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateContentCommand;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateUnitCommand;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class AsnCommandMapper {

    private static final String LPN_PATH_DELIMITER = "/";

    public AdvancedShippingNoticeJpa toEntity(CreateAsnCommand command) {
        AdvancedShippingNoticeJpa delivery = AdvancedShippingNoticeJpa.create(
                command.externalId(),
                command.asnNumber(),
                command.warehouseId(),
                command.vendorName(),
                command.expectedArrivalDate()
        );

        Map<String, List<CreateContentCommand>> contentsByParentLpn = command.contents().stream()
                .collect(Collectors.groupingBy(CreateContentCommand::parentLpn));

        Map<String, HandlingUnitJpa> createdUnits = new HashMap<>();
        List<CreateUnitCommand> sortedUnits = sortUnitsByHierarchy(command.units());

        sortedUnits.forEach(unitCmd -> {
            HandlingUnitJpa parent = unitCmd.parentLpn() != null ? createdUnits.get(unitCmd.parentLpn()) : null;
            String path = (parent != null ? parent.getPath() + LPN_PATH_DELIMITER : "") + unitCmd.lpn();

            HandlingUnitType type = unitCmd.type() != null && !unitCmd.type().isBlank()
                    ? HandlingUnitType.valueOf(unitCmd.type().trim().toUpperCase(Locale.ROOT))
                    : HandlingUnitType.DEFAULT;
            HandlingUnitJpa unit = HandlingUnitJpa.create(
                    unitCmd.lpn(),
                    path,
                    parent,
                    delivery,
                    type
            );

            contentsByParentLpn.getOrDefault(unitCmd.lpn(), Collections.emptyList())
                    .forEach(contentCmd -> unit.fillWithContent(contentCmd.sku(), contentCmd.quantity()));

            delivery.addHandlingUnit(unit);
            createdUnits.put(unitCmd.lpn(), unit);
        });

        return delivery;
    }

    private List<CreateUnitCommand> sortUnitsByHierarchy(List<CreateUnitCommand> units) {
        List<CreateUnitCommand> result = new ArrayList<>();
        List<CreateUnitCommand> remaining = new ArrayList<>(units);

        while (!remaining.isEmpty()) {
            List<CreateUnitCommand> ready = remaining.stream()
                    .filter(u -> u.parentLpn() == null || result.stream()
                            .anyMatch(r -> r.lpn().equals(u.parentLpn())))
                    .toList();
            if (ready.isEmpty()) {
                throw new IllegalArgumentException("Cyclic or missing parent LPN detected in handling unit hierarchy.");
            }
            result.addAll(ready);
            remaining.removeAll(ready);
        }
        return result;
    }
}
