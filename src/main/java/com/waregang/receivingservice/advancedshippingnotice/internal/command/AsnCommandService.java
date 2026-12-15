package com.waregang.receivingservice.advancedshippingnotice.internal.command;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AsnErrorCode;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateAsnCommand;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.mapper.AsnCommandMapper;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.persistance.AdvancedShippingNoticeRepositoryJpa;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseExceptionTranslator;
import com.waregang.receivingservice.receivingprocess.dto.AsnInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

@RequiredArgsConstructor
@Service
// Use Cases are redundant now, that's the reason it looks a lil messy
public class AsnCommandService {

    private final AdvancedShippingNoticeRepositoryJpa asnRepository;
    private final AsnCommandMapper commandMapper;
    private final DatabaseExceptionTranslator databaseExceptionTranslator;

    @Transactional
    public UUID createAsn(CreateAsnCommand command, String managerWarehouseId) {
        if (!Objects.equals(managerWarehouseId, command.warehouseId())) {
            throw AppException.of(AsnErrorCode.WAREHOUSE_MISMATCH)
                    .with("actual_wh", managerWarehouseId)
                    .with("expected_wh", command.warehouseId());
        }
        try {
            AdvancedShippingNoticeJpa asn = asnRepository.saveAndFlush(commandMapper.toEntity(command));
            return asn.getId();
        } catch (DataIntegrityViolationException e) {
            throw databaseExceptionTranslator.translate(e);
        }
    }

    @Transactional
    public AsnInfo markAsArrived(String asnNumber, String managerWarehouseId) {
        AdvancedShippingNoticeJpa asn = asnRepository.findByAsnNumber(asnNumber)
                .orElseThrow(() -> AppException.of(AsnErrorCode.ASN_NOT_FOUND)
                        .with("asn_number", asnNumber));

        asn.markAsArrived(managerWarehouseId);

        return new AsnInfo(
                asn.getId(),
                asn.getWarehouseId(),
                asn.getReceivingMode(),
                asn.getAsnNumber()
        );
    }

    @Transactional
    public void closeAsn(UUID asnId) {
        AdvancedShippingNoticeJpa asn = asnRepository.findById(asnId)
                .orElseThrow(() -> AppException.of(AsnErrorCode.ASN_NOT_FOUND)
                        .with("asn_id", asnId));

        asn.close();
    }
}
