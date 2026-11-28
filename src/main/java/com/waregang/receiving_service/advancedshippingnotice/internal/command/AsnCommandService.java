package com.waregang.receiving_service.advancedshippingnotice.internal.command;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.advancedshippingnotice.internal.command.dto.CreateAsnCommand;
import com.waregang.receiving_service.advancedshippingnotice.internal.command.mapper.AsnCommandMapper;
import com.waregang.receiving_service.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receiving_service.advancedshippingnotice.internal.infrastructure.persistance.AdvancedShippingNoticeRepositoryJpa;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.AsnErrorCode;
import com.waregang.receiving_service.receivingprocess.AsnInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@RequiredArgsConstructor
@Service
// Use Cases are redundant now, that's the reason it looks a lil messy
public class

AsnCommandService {

    private final AdvancedShippingNoticeRepositoryJpa asnRepository;
    private final AsnCommandMapper commandMapper;

    @Transactional
    public UUID createAsn(CreateAsnCommand command) {
        AdvancedShippingNoticeJpa asn = asnRepository.save(commandMapper.toEntity(command));
        return asn.getId();
    }

    @Transactional(propagation = Propagation.MANDATORY)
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

    @Transactional(propagation = Propagation.MANDATORY)
    public void closeAsn(UUID asnId) {
        AdvancedShippingNoticeJpa asn = asnRepository.findById(asnId)
                .orElseThrow(() -> AppException.of(AsnErrorCode.ASN_NOT_FOUND)
                        .with("asn_id", asnId));

        asn.close();
    }
}
