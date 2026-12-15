package com.waregang.receivingservice.advancedshippingnotice.command;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AsnErrorCode;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateAsnCommand;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateContentCommand;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateUnitCommand;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.mapper.AsnCommandMapper;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.persistance.AdvancedShippingNoticeRepositoryJpa;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseExceptionTranslator;
import com.waregang.receivingservice.receivingprocess.dto.AsnInfo;
import com.waregang.receivingservice.testutils.mothers.AdvancedShippingNoticeJpaMother;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AsnCommandServiceTest {

    private static final String VALID_WH = "WH-001";
    private static final String ASN_NUMBER = "ASN-001";
    private static final String LPN = "LPN-001";
    private static final String SKU = "SKU-001";
    private static final Long QUANTITY = 10L;

    @Mock private AdvancedShippingNoticeRepositoryJpa asnRepository;
    @Mock private AsnCommandMapper commandMapper;
    @Mock private DatabaseExceptionTranslator databaseExceptionTranslator;

    @InjectMocks private AsnCommandService commandService;

    @Test
    void createAsn_validCommand_savesAndReturnsId() {
        CreateAsnCommand command = givenCreateAsnCommand();
        AdvancedShippingNoticeJpa entity = AdvancedShippingNoticeJpaMother.expectedAsn(VALID_WH);
        when(commandMapper.toEntity(command)).thenReturn(entity);
        when(asnRepository.saveAndFlush(entity)).thenReturn(entity);

        UUID asnId = commandService.createAsn(command, VALID_WH);

        assertThat(asnId).isEqualTo(entity.getId());
        verify(asnRepository).saveAndFlush(entity);
    }

    @Test
    void createAsn_duplicateConstraint_translatesDataIntegrityViolation() {
        CreateAsnCommand command = givenCreateAsnCommand();
        AdvancedShippingNoticeJpa entity = AdvancedShippingNoticeJpaMother.expectedAsn(VALID_WH);
        DataIntegrityViolationException dbException = new DataIntegrityViolationException("duplicate");
        AppException translated = AppException.of(AsnErrorCode.ASN_NUMBER_ALREADY_EXISTS);
        when(commandMapper.toEntity(command)).thenReturn(entity);
        when(asnRepository.saveAndFlush(entity)).thenThrow(dbException);
        when(databaseExceptionTranslator.translate(dbException)).thenReturn(translated);

        assertThatThrownBy(() -> commandService.createAsn(command, VALID_WH))
                .isSameAs(translated);

        verify(databaseExceptionTranslator).translate(dbException);
    }

    @Test
    void createAsn_mismatchedWarehouse_throwsWarehouseMismatchAndNeverSaves() {
        CreateAsnCommand command = givenCreateAsnCommand();

        assertThatThrownBy(() -> commandService.createAsn(command, "WH-999"))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.WAREHOUSE_MISMATCH);

        verifyNoInteractions(commandMapper, asnRepository, databaseExceptionTranslator);
    }

    @Test
    void markAsArrived_matchingWarehouse_marksArrivedAndReturnsInfo() {
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.expectedAsn(VALID_WH);
        when(asnRepository.findByAsnNumber(ASN_NUMBER)).thenReturn(Optional.of(asn));

        AsnInfo info = commandService.markAsArrived(ASN_NUMBER, VALID_WH);

        assertThat(info.id()).isEqualTo(asn.getId());
        assertThat(info.asnNumber()).isEqualTo(asn.getAsnNumber());
        assertThat(info.warehouseId()).isEqualTo(VALID_WH);
        assertThat(asn.getStatus()).isEqualTo(AdvancedShippingNoticeStatus.ARRIVED);
    }

    @Test
    void markAsArrived_nonExistentAsnNumber_throwsAppException() {
        when(asnRepository.findByAsnNumber(ASN_NUMBER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> commandService.markAsArrived(ASN_NUMBER, VALID_WH))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);
    }

    @Test
    void closeAsn_existingArrivedAsn_closesAsn() {
        UUID asnId = UUID.randomUUID();
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.arrivedAsn(VALID_WH);
        when(asnRepository.findById(asnId)).thenReturn(Optional.of(asn));

        commandService.closeAsn(asnId);

        assertThat(asn.getStatus()).isEqualTo(AdvancedShippingNoticeStatus.CLOSED);
    }

    @Test
    void closeAsn_nonExistentId_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(asnRepository.findById(asnId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> commandService.closeAsn(asnId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);
    }

    private CreateAsnCommand givenCreateAsnCommand() {
        return new CreateAsnCommand(
                "EXT-001",
                ASN_NUMBER,
                VALID_WH,
                "Vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(new CreateUnitCommand("DEFAULT", LPN, null)),
                List.of(new CreateContentCommand(LPN, SKU, QUANTITY))
        );
    }
}
