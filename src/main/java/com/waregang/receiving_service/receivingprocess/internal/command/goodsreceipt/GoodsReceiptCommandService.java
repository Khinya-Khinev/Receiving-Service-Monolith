package com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.receivingprocess.dto.AsnInfo;
import com.waregang.receiving_service.receivingprocess.AsnReceivingPort;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.dto.CloseReceivingCommand;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingCommand;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingResult;
import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receiving_service.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.jpa_repositories.GoodsReceiptRepositoryJpa;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.jpa_repositories.WorkerReceivingSessionRepositoryJpa;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Service
public class GoodsReceiptCommandService {

    private static final String RECEIPT_ID = "receipt_id";

    private final ApplicationEventPublisher eventPublisher;
    private final AsnReceivingPort asnReceivingPort;
    private final GoodsReceiptRepositoryJpa goodsReceiptRepositoryJpa;
    private final WorkerReceivingSessionRepositoryJpa workerSessionRepository;

    @Transactional
    public StartReceivingResult startReceiving(StartReceivingCommand command) {
        AsnInfo asn = asnReceivingPort.findAndMarkAsArrived(command.asnNumber(), command.managerWarehouseId());

        GoodsReceiptJpa receipt = GoodsReceiptJpa.open(
                command.managerId(),
                asn.id(),
                asn.warehouseId(),
                command.receivingMode(), // it can be different from ASN
                asn.asnNumber(),
                command.gateNumber()
        );

        goodsReceiptRepositoryJpa.save(receipt);

        receipt.pullDomainEvents().forEach(eventPublisher::publishEvent);

        return new StartReceivingResult(receipt.getId(), asn.receivingMode());
    }

    @Transactional
    public void closeReceiving(CloseReceivingCommand command) {
        GoodsReceiptJpa receipt = goodsReceiptRepositoryJpa.findWithLockById(command.receiptId())
                .orElseThrow(() -> AppException.of(ReceivingErrorCode.RECEIPT_NOT_FOUND)
                        .with(RECEIPT_ID, command.receiptId()));

        if (receipt.getStatus() != GoodsReceiptStatus.OPEN) {
            throw AppException.of(ReceivingErrorCode.RECEIPT_INVALID_STATE)
                    .with("expected_status", GoodsReceiptStatus.OPEN)
                    .with("actual_status", receipt.getStatus())
                    .with(RECEIPT_ID, command.receiptId());
        }

        if (workerSessionRepository.existsByReceiptIdAndStatus(
                command.receiptId(),
                WorkerReceivingSessionStatus.IN_PROCESS
        )) {
            throw AppException.of(ReceivingErrorCode.RECEIPT_INVALID_STATE)
                    .with(RECEIPT_ID, command.receiptId())
                    .with("reason", "some workers joined receipt");
        }

        asnReceivingPort.closeAsn(receipt.getAsnId());
        receipt.close();

        goodsReceiptRepositoryJpa.save(receipt);

        receipt.pullDomainEvents().forEach(eventPublisher::publishEvent);
    }
}
