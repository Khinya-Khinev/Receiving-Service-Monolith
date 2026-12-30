package com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.validation;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.*;
import java.util.stream.Collectors;

public class AsnRequestValidator implements ConstraintValidator<ValidAsnRequest, CreateAsnRequest> {

    private static final String UNIT_REQUESTS_NODE = "unitRequests";
    private static final String PARENT_LPN_NODE = "parentLpn";

    @Override
    public boolean isValid(CreateAsnRequest request, ConstraintValidatorContext context) {
        if (request == null || request.unitRequests() == null || request.contents() == null) {
            return true;
        }

        context.disableDefaultConstraintViolation();

        List<CreateUnitRequest> units = request.unitRequests();
        List<CreateContentRequest> contents = request.contents();

        if (units.stream().anyMatch(Objects::isNull) || contents.stream().anyMatch(Objects::isNull)) {
            addNullElementViolations(units, contents, context);
            return false;
        }

        Set<String> unitLpns = new HashSet<>();
        boolean uniqueLpns = validateUniqueUnitLpns(units, unitLpns, context);

        boolean isValid = uniqueLpns;
        isValid &= validateContentParentLpns(contents, unitLpns, context);
        isValid &= validateUnitParentLpns(units, unitLpns, context);
        isValid &= validateLeafUnitsHaveContent(units, contents, context);
        isValid &= validateHasRootUnit(units, context);
        isValid &= validateNoCycles(units, context);

        return isValid;
    }

    private void addNullElementViolations(List<CreateUnitRequest> units,
                                          List<CreateContentRequest> contents,
                                          ConstraintValidatorContext context) {
        for (int i = 0; i < units.size(); i++) {
            if (units.get(i) == null) {
                addViolation(context, "Handling unit must not be null.", UNIT_REQUESTS_NODE, i, "lpn");
            }
        }
        for (int i = 0; i < contents.size(); i++) {
            if (contents.get(i) == null) {
                addViolation(context, "Content item must not be null.", "contents", i, PARENT_LPN_NODE);
            }
        }
    }

    private boolean validateUniqueUnitLpns(List<CreateUnitRequest> units,
                                           Set<String> seenLpns,
                                           ConstraintValidatorContext context) {
        boolean valid = true;
        for (int i = 0; i < units.size(); i++) {
            String lpn = units.get(i).lpn();
            if (lpn != null && !seenLpns.add(lpn)) {
                valid = false;
                addViolation(context, "Duplicate LPN '" + lpn + "' is not allowed.", UNIT_REQUESTS_NODE, i, "lpn");
            }
        }
        return valid;
    }

    // 1. Все parentLpn существуют (в contents) -> contents[i].parentLpn
    private boolean validateContentParentLpns(List<CreateContentRequest> contents,
                                              Set<String> unitLpns,
                                              ConstraintValidatorContext context) {
        boolean valid = true;
        for (int i = 0; i < contents.size(); i++) {
            String parentLpn = contents.get(i).parentLpn();
            if (parentLpn != null && !unitLpns.contains(parentLpn)) {
                valid = false;
                addViolation(context,
                        "A non-existent LPN '" + parentLpn + "' is referenced.",
                        "contents", i, PARENT_LPN_NODE);
            }
        }
        return valid;
    }

    private boolean validateUnitParentLpns(List<CreateUnitRequest> units,
                                           Set<String> unitLpns,
                                           ConstraintValidatorContext context) {
        boolean valid = true;
        for (int i = 0; i < units.size(); i++) {
            String parentLpn = units.get(i).parentLpn();
            if (parentLpn != null && !unitLpns.contains(parentLpn)) {
                valid = false;
                addViolation(context,
                        "A non-existent LPN '" + parentLpn + "' is referenced.",
                        UNIT_REQUESTS_NODE, i, PARENT_LPN_NODE);
            }
        }
        return valid;
    }

    private boolean validateLeafUnitsHaveContent(List<CreateUnitRequest> units,
                                                 List<CreateContentRequest> contents,
                                                 ConstraintValidatorContext context) {
        Set<String> parentLpns = units.stream()
                .map(CreateUnitRequest::parentLpn)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Set<String> contentContainerLpns = contents.stream()
                .map(CreateContentRequest::parentLpn)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        boolean valid = true;
        for (int i = 0; i < units.size(); i++) {
            String lpn = units.get(i).lpn();
            if (!parentLpns.contains(lpn) && !contentContainerLpns.contains(lpn)) {
                valid = false;
                addViolation(context,
                        "A leaf unit '" + lpn + "' must not be empty.",
                        UNIT_REQUESTS_NODE, i, "lpn");
            }
        }
        return valid;
    }

    private boolean validateHasRootUnit(List<CreateUnitRequest> units,
                                        ConstraintValidatorContext context) {
        if (!units.isEmpty() && units.stream().allMatch(u -> u.parentLpn() != null)) {
            context.buildConstraintViolationWithTemplate("At least one root unit (without parentLpn) is required.")
                    .addPropertyNode(UNIT_REQUESTS_NODE)
                    .addConstraintViolation();
            return false;
        }
        return true;
    }

    private boolean validateNoCycles(List<CreateUnitRequest> units,
                                     ConstraintValidatorContext context) {
        Set<String> cyclicLpns = findCyclicLpns(units);
        if (cyclicLpns.isEmpty()) {
            return true;
        }

        for (int i = 0; i < units.size(); i++) {
            String lpn = units.get(i).lpn();
            if (cyclicLpns.contains(lpn)) {
                addViolation(context,
                        "Cyclic dependency detected in unit hierarchy for LPN '" + lpn + "'.",
                        UNIT_REQUESTS_NODE, i, PARENT_LPN_NODE);
            }
        }
        return false;
    }

    private void addViolation(ConstraintValidatorContext context,
                              String message,
                              String listProperty,
                              int index,
                              String fieldProperty) {
        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode(listProperty)
                .addPropertyNode(fieldProperty)
                .inIterable().atIndex(index)
                .addConstraintViolation();
    }

    private Set<String> findCyclicLpns(List<CreateUnitRequest> units) {
        Map<String, String> parentMap = buildParentMap(units);
        Set<String> cyclicNodes = new HashSet<>();
        Set<String> visited = new HashSet<>();

        for (String startNode : parentMap.keySet()) {
            if (!visited.contains(startNode)) {
                tracePathForCycle(startNode, parentMap, visited, cyclicNodes);
            }
        }
        return cyclicNodes;
    }

    private Map<String, String> buildParentMap(List<CreateUnitRequest> units) {
        Map<String, String> parentMap = new HashMap<>();
        for (CreateUnitRequest u : units) {
            if (u.lpn() != null && u.parentLpn() != null && !u.parentLpn().isEmpty()) {
                parentMap.put(u.lpn(), u.parentLpn());
            }
        }
        return parentMap;
    }

    private void tracePathForCycle(String startNode,
                                   Map<String, String> parentMap,
                                   Set<String> visited,
                                   Set<String> cyclicNodes) {
        List<String> currentPath = new ArrayList<>();
        String curr = startNode;

        while (curr != null && parentMap.containsKey(curr) && !visited.contains(curr)) {
            visited.add(curr);
            currentPath.add(curr);
            curr = parentMap.get(curr);
        }

        int cycleStartIndex = currentPath.indexOf(curr);
        if (cycleStartIndex != -1) {
            cyclicNodes.addAll(currentPath.subList(cycleStartIndex, currentPath.size()));
        }
    }
}
