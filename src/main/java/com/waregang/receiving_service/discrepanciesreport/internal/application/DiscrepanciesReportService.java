package com.waregang.receiving_service.discrepanciesreport.internal.application;

import com.waregang.receiving_service.discrepanciesreport.AsnDiscrepancyPort;
import com.waregang.receiving_service.common.SkuQuantityDto;
import com.waregang.receiving_service.discrepanciesreport.internal.model.DiscrepanciesReport;
import com.waregang.receiving_service.discrepanciesreport.internal.model.DiscrepancyLine;
import com.waregang.receiving_service.discrepanciesreport.internal.model.DiscrepancyType;
import com.waregang.receiving_service.receivingprocess.event.ClosedGoodsReceiptEvent;
import com.waregang.receiving_service.receivingprocess.ReceivingQueryApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@RequiredArgsConstructor

@Service
public class DiscrepanciesReportService {
    private final DiscrepanciesReportPort port;
    private final AsnDiscrepancyPort asnPort;
    private final ReceivingQueryApi receivingQueryApi;

    @Transactional(readOnly = true)
    public void processClosedEvent(ClosedGoodsReceiptEvent event) {
        final List<DiscrepancyLine> discrepancies = new ArrayList<>();

        Map<String, Long> actual = receivingQueryApi
                .findActualSkuQuantitiesByReceiptId(event.receiptId())
                .stream()
                .collect(Collectors.toMap(SkuQuantityDto::sku, SkuQuantityDto::quantity));

        Map<String, Long> expected = asnPort
                .findExpectedSkuQuantities(event.asnId())
                .stream()
                .collect(Collectors.toMap(SkuQuantityDto::sku, SkuQuantityDto::quantity));

        Set<String> keySet = new HashSet<>(expected.keySet());
        keySet.addAll(actual.keySet());

        keySet.forEach(sku -> {
            long expectedQty = expected.getOrDefault(sku, 0L);
            long actualQty = actual.getOrDefault(sku, 0L);

            if (isMissing(expectedQty, actualQty))
                discrepancies.add(
                        recordDiscrepancy(sku, expectedQty, actualQty)
                );
            else if (isSubstitution(expectedQty, actualQty))
                discrepancies.add(
                        recordSubstitution(sku, expectedQty, actualQty)
                );
            else if (expectedQty != actualQty)
                discrepancies.add(
                        recordDiscrepancy(sku, expectedQty, actualQty)
                );

        });

        if (!discrepancies.isEmpty()) {
            port.sendReport(new DiscrepanciesReport(
                    event.asnId(),
                    event.receiptId(),
                    discrepancies
            ));
        }
    }

    private DiscrepancyLine recordSubstitution(String sku, long expected, long actual) {
        return new DiscrepancyLine(
                sku,
                expected,
                actual,
                DiscrepancyType.SUBSTITUTION
        );
    }

    private DiscrepancyLine recordDiscrepancy(String sku, long expected, long actual) {
        DiscrepancyType type = (expected - actual) > 0 ? DiscrepancyType.SHORTAGE : DiscrepancyType.SURPLUS;

        return new DiscrepancyLine(
                sku,
                expected,
                actual,
                type
        );
    }

    private boolean isMissing(long expected, long actual) {
        return expected > 0 && actual == 0;
    }

    private boolean isSubstitution(long expected, long actual) {
        return expected == 0 && actual > 0;
    }
}