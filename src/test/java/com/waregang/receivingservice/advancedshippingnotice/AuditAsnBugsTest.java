package com.waregang.receivingservice.advancedshippingnotice;

import com.khinya.exceptionhandling.ExceptionHandlingAutoConfiguration;
import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.AdvancedShippingNoticeController;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.validation.AsnRequestValidator;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateAsnCommand;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateContentCommand;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateUnitCommand;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.mapper.AsnCommandMapper;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitType;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query.AsnQueryRepository;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query.AsnSearchQueryRepository;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query.HandlingUnitSearchQueryRepository;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.persistance.ContentRepositoryJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.persistance.HandlingUnitRepositoryJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.specifications.AdvancedShippingNoticeSpecification;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.AsnQueryService;
import com.waregang.receivingservice.idempotency.internal.web.IdempotencyInterceptor;
import com.waregang.receivingservice.idempotency.internal.config.WebMvcConfig;
import com.waregang.receivingservice.receivingprocess.ReceivingTotalsApi;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.security.configuration.SecurityConfiguration;
import com.waregang.receivingservice.security.configuration.SessionAuthenticationLoggingFilter;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regression tests for audit findings M-19, M-20, M-21, M-23, M-24, and M-26
 * in {@code advancedshippingnotice}.
 */
class AuditAsnBugsTest {

    // M-19: CreateUnitCommand.type is ignored by AsnCommandMapper / HandlingUnitJpa and hardcoded to DEFAULT.
    @Test
    void asnCommandMapper_palletType_preservesPalletType() {
        AsnCommandMapper mapper = new AsnCommandMapper();
        CreateAsnCommand command = new CreateAsnCommand(
                "EXT-1",
                "ASN-1",
                "WH-001",
                "Acme",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(new CreateUnitCommand("PALLET", "PAL-1", null)),
                List.of(new CreateContentCommand("PAL-1", "SKU-1", 10L))
        );

        AdvancedShippingNoticeJpa entity = mapper.toEntity(command);

        assertThat(entity.getHandlingUnits())
                .extracting(HandlingUnitJpa::getType)
                .as("M-19: HandlingUnitJpa.type must preserve the requested PALLET type instead of hardcoding DEFAULT")
                .containsExactly(HandlingUnitType.PALLET);
    }

    // M-21: null element in unitRequests throws NullPointerException inside AsnRequestValidator (HTTP 500).
    @Test
    void validator_nullUnitElement_doesNotThrowNpe() {
        AsnRequestValidator validator = new AsnRequestValidator();
        ConstraintValidatorContext context = stubValidatorContext();
        CreateAsnRequest request = new CreateAsnRequest(
                "EXT-1",
                "ASN-1",
                "WH-001",
                "Acme",
                Instant.now().plus(1, ChronoUnit.DAYS),
                Arrays.asList((CreateUnitRequest) null),
                List.of(new CreateContentRequest("PAL-1", "SKU-1", 1L))
        );

        assertThatCode(() -> validator.isValid(request, context))
                .as("M-21: null list element must produce a validation failure, not NullPointerException")
                .doesNotThrowAnyException();
    }

    // M-21: Duplicate LPN overwrites earlier cycle in buildParentMap and passes validation.
    @Test
    void validator_duplicateLpnMaskingCycle_returnsFalse() {
        AsnRequestValidator validator = new AsnRequestValidator();
        ConstraintValidatorContext context = stubValidatorContext();
        CreateAsnRequest request = new CreateAsnRequest(
                "EXT-1",
                "ASN-1",
                "WH-001",
                "Acme",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(
                        new CreateUnitRequest("PALLET", "ROOT", null),
                        new CreateUnitRequest("BOX", "A", "B"),
                        new CreateUnitRequest("BOX", "B", "A"),
                        new CreateUnitRequest("BOX", "A", "ROOT")
                ),
                List.of(
                        new CreateContentRequest("A", "SKU-1", 5L),
                        new CreateContentRequest("B", "SKU-1", 5L)
                )
        );

        boolean valid = validator.isValid(request, context);

        assertThat(valid)
                .as("M-21: duplicate LPNs must be rejected by AsnRequestValidator instead of overwriting parentMap")
                .isFalse();
    }

    // M-23: hasWarehouseId must fail-closed (disjunction), not fail-open (conjunction), for null/blank warehouseId.
    @Test
    @SuppressWarnings("unchecked")
    void hasWarehouseId_nullOrBlank_failsClosedWithDisjunction() {
        Root<AdvancedShippingNoticeJpa> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Predicate disjunction = mock(Predicate.class);
        when(cb.disjunction()).thenReturn(disjunction);

        Predicate result = AdvancedShippingNoticeSpecification.hasWarehouseId("   ").toPredicate(root, query, cb);

        verify(cb, never()).conjunction();
        assertThat(result)
                .as("M-23: blank warehouseId must fail-closed with disjunction()")
                .isSameAs(disjunction);
    }

    // M-24: Reading another warehouse's ASN must return 403 or 404, not 409 Conflict (which leaks UUID existence).
    @Test
    void getById_differentWarehouse_throws403Or404InsteadOf409() {
        UUID asnId = UUID.randomUUID();
        AsnQueryRepository asnQueryRepository = mock(AsnQueryRepository.class);
        AsnQueryService service = new AsnQueryService(
                asnQueryRepository,
                mock(AsnSearchQueryRepository.class),
                mock(HandlingUnitSearchQueryRepository.class),
                mock(HandlingUnitRepositoryJpa.class),
                mock(ContentRepositoryJpa.class),
                mock(ReceivingTotalsApi.class)
        );
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.of("WH-OTHER"));

        AppException ex = catchThrowableOfType(AppException.class, () -> service.getById(asnId, "WH-001"));

        assertThat(ex).isNotNull();
        assertThat(ex.getErrorCode().getHttpStatus())
                .as("M-24: cross-warehouse ASN read should return 403 or 404, not 409 Conflict")
                .isIn(HttpStatus.FORBIDDEN, HttpStatus.NOT_FOUND);
    }

    // M-26: AdvancedShippingNoticeJpa.close() should be idempotent for already CLOSED ASNs.
    @Test
    void close_alreadyClosedAsn_isIdempotent() {
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpa.create(
                "EXT-1", "ASN-1", "WH-001", "Acme", Instant.now().plus(1, ChronoUnit.DAYS));
        asn.markAsArrived("WH-001");
        asn.close();

        assertThatCode(asn::close)
                .as("M-26: calling close() on an already CLOSED ASN must be idempotent")
                .doesNotThrowAnyException();
    }

    private static ConstraintValidatorContext stubValidatorContext() {
        return mock(ConstraintValidatorContext.class, org.mockito.Mockito.RETURNS_DEEP_STUBS);
    }

    // M-20: @Past on from_date blocks searching for future expected arrivals (while CreateAsnRequest requires @Future).
    @Nested
    @ActiveProfiles("test")
    @ImportAutoConfiguration(ExceptionHandlingAutoConfiguration.class)
    @WebMvcTest(controllers = AdvancedShippingNoticeController.class,
            excludeFilters = @ComponentScan.Filter(
                    type = FilterType.ASSIGNABLE_TYPE,
                    classes = {
                            WebMvcConfig.class,
                            IdempotencyInterceptor.class,
                            SecurityConfiguration.class,
                            SessionAuthenticationLoggingFilter.class
                    }
            ))
    @WithMockUser(authorities = "MANAGER")
    class FutureFromDateSearchTest {

        @Autowired private MockMvcTester mockMvcTester;
        @MockitoBean private AsnCommandService commandService;
        @MockitoBean private AsnQueryService queryService;

        @Test
        void getAsnsWithFilters_futureFromDate_returns200() {
            UserPrincipal manager = UserPrincipalMother.manager("WH-001");
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(manager, null, manager.authorities()));
            when(queryService.search(any(Pageable.class), any())).thenReturn(Page.empty());

            Instant futureDate = Instant.now().plus(7, ChronoUnit.DAYS);
            mockMvcTester.get()
                    .uri("/api/receiving-service/asns/v2/search?from_date=" + futureDate)
                    .assertThat()
                    .as("M-20: searching expected future arrivals by from_date must return 200, not 400 (@Past)")
                    .hasStatus(HttpStatus.OK);
        }
    }
}
