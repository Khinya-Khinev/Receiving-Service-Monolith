package com.waregang.receivingservice.receivingprocess;

import com.khinya.exceptionhandling.ExceptionHandlingAutoConfiguration;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.idempotency.internal.web.IdempotencyInterceptor;
import com.waregang.receivingservice.idempotency.internal.config.WebMvcConfig;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.ReceivingProcessController;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.ReceivingProcessCommandService;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receivingservice.receivingprocess.internal.domain.WorkerReceivingSessionJpa;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.ReceivedContentQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.ReceivedUnitQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.WorkerSessionQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.specifications.GoodsReceiptSpecification;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.ReceivingQueryService;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection.ReceivedUnitNodeProjection;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.security.configuration.SecurityConfiguration;
import com.waregang.receivingservice.security.configuration.SessionAuthenticationLoggingFilter;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regression tests for audit findings M-22, M-23, M-27, and M-32 in {@code receivingprocess}.
 */
class AuditReceivingBugsTest {

    // M-22: '/' inside LPN corrupts materialized path and getCurrentUnitLpn() returns only the suffix after '/'.
    @Test
    void navigateToUnit_lpnContainingSlash_rejectsOrPreservesFullLpn() {
        WorkerReceivingSessionJpa session = WorkerReceivingSessionJpa.createWithBundledWorker(
                UserPrincipalMother.worker("WH-001"), UUID.randomUUID(), ReceivingMode.ASN_MATCHING, UUID.randomUUID());
        UUID unitId = UUID.randomUUID();
        String lpnWithSlash = "PALLET/01";

        try {
            session.navigateToUnit(unitId, lpnWithSlash);
            assertThat(session.getCurrentUnitLpn())
                    .as("M-22: LPN containing '/' must not be silently truncated by lastIndexOf('/')")
                    .isEqualTo(lpnWithSlash);
        } catch (RuntimeException expectedRejection) {
            assertThat(expectedRejection).isNotNull();
        }
    }

    // M-23: GoodsReceiptSpecification.hasWarehouseId must fail-closed (disjunction) on null/blank warehouseId.
    @Test
    @SuppressWarnings("unchecked")
    void hasWarehouseId_nullOrBlank_failsClosedWithDisjunction() {
        Root<GoodsReceiptJpa> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Predicate disjunction = mock(Predicate.class);
        when(cb.disjunction()).thenReturn(disjunction);

        Predicate result = GoodsReceiptSpecification.hasWarehouseId(null).toPredicate(root, query, cb);

        verify(cb, never()).conjunction();
        assertThat(result)
                .as("M-23: null warehouseId must fail-closed with disjunction()")
                .isSameAs(disjunction);
    }

    // M-32: Orphan unit whose parentUnitId points outside the session must not be silently dropped.
    @Test
    void findRootUnitsByWorkerSessionId_orphanUnit_throwsExceptionInsteadOfDropping() {
        UUID sessionId = UUID.randomUUID();
        UUID orphanId = UUID.randomUUID();
        UUID missingParentId = UUID.randomUUID();

        ReceivedUnitQueryRepository unitRepo = mock(ReceivedUnitQueryRepository.class);
        ReceivedContentQueryRepository contentRepo = mock(ReceivedContentQueryRepository.class);
        WorkerSessionQueryRepository sessionRepo = mock(WorkerSessionQueryRepository.class);
        when(sessionRepo.findStatusById(sessionId))
                .thenReturn(java.util.Optional.of(com.waregang.receivingservice.receivingprocess.internal.domain.WorkerReceivingSessionStatus.COMPLETED));
        when(unitRepo.findAllUnitsByWorkerSessionId(sessionId))
                .thenReturn(List.of(new ReceivedUnitNodeProjection(orphanId, "ORPHAN-1", missingParentId)));
        when(contentRepo.findAllContentsByWorkerSessionId(sessionId)).thenReturn(List.of());

        ReceivingQueryService service = new ReceivingQueryService(
                mock(AsnReceivingPort.class),
                sessionRepo,
                mock(com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.GoodsReceiptQueryRepository.class),
                unitRepo,
                contentRepo
        );

        assertThatThrownBy(() -> service.findRootUnitsByWorkerSessionId(sessionId))
                .as("M-32: orphan/cyclic handling units must fail loudly instead of being silently dropped")
                .isInstanceOf(RuntimeException.class);
    }

    // M-27: GET /validations/lpn/{lpn} and /validations/sku/{sku} declare JSON DTOs but return empty 200 OK body.
    @Nested
    @ActiveProfiles("test")
    @ImportAutoConfiguration(ExceptionHandlingAutoConfiguration.class)
    @WebMvcTest(controllers = ReceivingProcessController.class,
            excludeFilters = @ComponentScan.Filter(
                    type = FilterType.ASSIGNABLE_TYPE,
                    classes = {
                            WebMvcConfig.class,
                            IdempotencyInterceptor.class,
                            SecurityConfiguration.class,
                            SessionAuthenticationLoggingFilter.class
                    }
            ))
    @WithMockUser(authorities = "WORKER")
    class ValidationEndpointsBodyTest {

        @Autowired private MockMvcTester mockMvcTester;
        @MockitoBean private ReceivingProcessCommandService commandService;
        @MockitoBean private ReceivingQueryService queryService;

        @Test
        void checkIfLpnInAsn_validLpn_returnsDeclaredJsonBody() throws Exception {
            UserPrincipal worker = UserPrincipalMother.worker("WH-001");
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(worker, null, worker.authorities()));
            doNothing().when(queryService).checkIfLpnInAsn(worker, "LPN-1");

            var result = mockMvcTester.get()
                    .uri("/api/receiving-service/receiving-sessions/v2/validations/lpn/LPN-1")
                    .exchange();

            assertThat(result).hasStatus(HttpStatus.OK);
            assertThat(result.getResponse().getContentAsString())
                    .as("M-27: GET /validations/lpn/{lpn} declares LpnInAsnResponse JSON body but returns empty body")
                    .isNotBlank();
            assertThat(result).bodyJson().extractingPath("$.lpn").isEqualTo("LPN-1");
            assertThat(result).bodyJson().extractingPath("$.isInAsn").isEqualTo(true);
        }

        @Test
        void checkIfSkuInAsn_validSku_returnsDeclaredJsonBody() throws Exception {
            UserPrincipal worker = UserPrincipalMother.worker("WH-001");
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(worker, null, worker.authorities()));
            doNothing().when(queryService).checkIfSkuInAsn(worker, "SKU-1");

            var result = mockMvcTester.get()
                    .uri("/api/receiving-service/receiving-sessions/v2/validations/sku/SKU-1")
                    .exchange();

            assertThat(result).hasStatus(HttpStatus.OK);
            assertThat(result.getResponse().getContentAsString())
                    .as("M-27: GET /validations/sku/{sku} declares SkuInAsnResponse JSON body but returns empty body")
                    .isNotBlank();
            assertThat(result).bodyJson().extractingPath("$.sku").isEqualTo("SKU-1");
            assertThat(result).bodyJson().extractingPath("$.isInAsn").isEqualTo(true);
        }
    }
}
