package com.waregang.receivingservice.audit;

import com.waregang.receivingservice.aichat.internal.application.MarkdownIngestionService;
import com.waregang.receivingservice.aichat.internal.config.AiChatProperties;
import com.waregang.receivingservice.common.fileutils.MarkdownDocumentParser;
import com.waregang.receivingservice.common.model.SkuQuantityDto;
import com.waregang.receivingservice.discrepanciesreport.AsnDiscrepancyPort;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportService;
import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receivingservice.putaway.internal.adapter.ForwardPutAwayRequest;
import com.waregang.receivingservice.putaway.internal.application.InventoryIntegrationService;
import com.waregang.receivingservice.putaway.internal.application.PutAwayMapper;
import com.waregang.receivingservice.receivingprocess.ReceivingQueryApi;
import com.waregang.receivingservice.receivingprocess.dto.ReceivedUnitStructureDto;
import com.waregang.receivingservice.receivingprocess.event.ClosedGoodsReceiptEvent;
import com.waregang.receivingservice.receivingprocess.event.WorkerSessionClosedEvent;
import com.waregang.receivingservice.user.internal.api.dto.RegisterUserRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regression tests for audit findings M-5, M-29, M-30, M-31, and M-37
 * across {@code user}, {@code putaway}, {@code discrepanciesreport}, and {@code aichat}.
 * M-35 (concurrent ingestion) is covered by {@code MarkdownIngestionIT} against real PostgreSQL advisory locks.
 */
class AuditDomainAndAiBugsTest {

    // M-5: RegisterUserRequest lacks @Size constraints on nickname, warehouseId, email, and password policy.
    @Test
    void registerUserRequest_overlongFieldsAndOneCharPassword_failValidation() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            RegisterUserRequest overlongNickname = new RegisterUserRequest(
                    "N".repeat(256), "WH-001", "a@example.com", "strong-password");
            RegisterUserRequest overlongWarehouse = new RegisterUserRequest(
                    "Nick", "W".repeat(256), "a@example.com", "strong-password");
            RegisterUserRequest oneCharPassword = new RegisterUserRequest(
                    "Nick", "WH-001", "a@example.com", "a");

            assertThat(validator.validate(overlongNickname))
                    .as("M-5: nickname > 255 chars must fail validation with 400, not DB 409")
                    .isNotEmpty();
            assertThat(validator.validate(overlongWarehouse))
                    .as("M-5: warehouseId > 255 chars must fail validation with 400, not DB 409")
                    .isNotEmpty();
            assertThat(validator.validate(oneCharPassword))
                    .as("M-5: single-character password should fail password policy validation")
                    .isNotEmpty();
        }
    }

    // M-29: Retrying submitForPutAway should keep the event timestamp stable instead of regenerating Instant.now().
    @Test
    void submitForPutAway_onRetry_keepsStableEventTimestamp() throws InterruptedException {
        UUID sessionId = UUID.randomUUID();
        ReceivingQueryApi queryApi = mock(ReceivingQueryApi.class);
        ExternalInventoryPutAwayPort putAwayPort = mock(ExternalInventoryPutAwayPort.class);
        InventoryIntegrationService service = new InventoryIntegrationService(putAwayPort, queryApi, new PutAwayMapper());
        ReceivedUnitStructureDto root = new ReceivedUnitStructureDto("PAL-1", List.of(), List.of());
        when(queryApi.findRootUnitsByWorkerSessionId(sessionId)).thenReturn(List.of(root));

        WorkerSessionClosedEvent event = new WorkerSessionClosedEvent(sessionId);
        service.submitForPutAway(event);
        Thread.sleep(15);
        service.submitForPutAway(event);

        ArgumentCaptor<ForwardPutAwayRequest> captor = ArgumentCaptor.forClass(ForwardPutAwayRequest.class);
        verify(putAwayPort, times(2)).forwardForPutAway(captor.capture());
        List<ForwardPutAwayRequest> calls = captor.getAllValues();
        assertThat(calls.get(1).timestamp())
                .as("M-29: retried put-away request must keep the original event timestamp")
                .isEqualTo(calls.get(0).timestamp());
    }

    // M-30: Case/whitespace differences in SKU produce false SHORTAGE + SUBSTITUTION pairs.
    @Test
    void processClosedEvent_caseAndWhitespaceSkuVariant_reportsNoDiscrepancy() {
        UUID asnId = UUID.randomUUID();
        UUID receiptId = UUID.randomUUID();
        DiscrepanciesReportPort reportPort = mock(DiscrepanciesReportPort.class);
        AsnDiscrepancyPort asnPort = mock(AsnDiscrepancyPort.class);
        ReceivingQueryApi receivingQueryApi = mock(ReceivingQueryApi.class);
        when(asnPort.findExpectedSkuQuantities(asnId)).thenReturn(List.of(new SkuQuantityDto("SKU-1", 10L)));
        when(receivingQueryApi.findActualSkuQuantitiesByReceiptId(receiptId)).thenReturn(List.of(new SkuQuantityDto("sku-1 ", 10L)));

        DiscrepanciesReportService service = new DiscrepanciesReportService(reportPort, asnPort, receivingQueryApi);
        service.processClosedEvent(new ClosedGoodsReceiptEvent(receiptId, asnId, "G1"));

        verify(reportPort, never())
                .sendReport(any());
    }

    // M-31: Empty worker sessions (0 handling units) should not be forwarded to ExternalInventoryPutAwayPort.
    @Test
    void submitForPutAway_emptySession_skipsForwarding() {
        UUID sessionId = UUID.randomUUID();
        ReceivingQueryApi queryApi = mock(ReceivingQueryApi.class);
        ExternalInventoryPutAwayPort putAwayPort = mock(ExternalInventoryPutAwayPort.class);
        InventoryIntegrationService service = new InventoryIntegrationService(putAwayPort, queryApi, new PutAwayMapper());
        when(queryApi.findRootUnitsByWorkerSessionId(sessionId)).thenReturn(List.of());

        service.submitForPutAway(new WorkerSessionClosedEvent(sessionId));

        verify(putAwayPort, never()).forwardForPutAway(any());
    }

    // M-37: ingestBytes skips FileUtils.sanitizeFilename so mixed-case seeded filenames are not lowercased.
    @Test
    void ingestBytes_mixedCaseFilename_normalizesSourceToLowercase() {
        List<Document> stored = new ArrayList<>();
        VectorStore fakeStore = mock(VectorStore.class);
        org.mockito.Mockito.doAnswer(inv -> {
            stored.addAll(inv.getArgument(0));
            return null;
        }).when(fakeStore).add(any());

        MarkdownIngestionService service = new MarkdownIngestionService(
                new MarkdownDocumentParser(),
                TokenTextSplitter.builder().withChunkSize(350).withMinChunkSizeChars(10).withMinChunkLengthToEmbed(5).build(),
                fakeStore,
                defaultAiChatProperties(),
                mock(org.springframework.jdbc.core.JdbcTemplate.class),
                org.springframework.transaction.support.TransactionOperations.withoutTransaction()
        );
        byte[] content = "# Rules\nWarehouse receiving regulations document content here.".getBytes(StandardCharsets.UTF_8);

        service.ingestBytes("Rules.MD", content, null);

        assertThat(stored).isNotEmpty();
        assertThat(stored.getFirst().getMetadata().get("source"))
                .as("M-37: ingestBytes must normalize source filename to lowercase like multipart ingest does")
                .isEqualTo("rules.md");
    }

    private static AiChatProperties defaultAiChatProperties() {
        return AiChatProperties.defaults();
    }
}
