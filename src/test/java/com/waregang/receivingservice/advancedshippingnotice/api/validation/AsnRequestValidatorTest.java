package com.waregang.receivingservice.advancedshippingnotice.api.validation;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.validation.AsnRequestValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class AsnRequestValidatorTest {

    private static final String EXTERNAL_ID = "EXT-001";
    private static final String ASN_NUMBER = "ASN-001";
    private static final String WAREHOUSE_ID = "WH-001";
    private static final String VENDOR_NAME = "Acme Supplies";
    private static final Instant FUTURE_DATE = Instant.parse("2030-01-15T10:00:00Z");

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    private final AsnRequestValidator directValidator = new AsnRequestValidator();

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void isValid_nullRequestOrNullCollections_returnsTrueWithoutBuildingViolations() {
        ConstraintValidatorContext context = mock(ConstraintValidatorContext.class);
        CreateAsnRequest nullUnits = new CreateAsnRequest(
                EXTERNAL_ID, ASN_NUMBER, WAREHOUSE_ID, VENDOR_NAME, FUTURE_DATE, null, List.of()
        );
        CreateAsnRequest nullContents = new CreateAsnRequest(
                EXTERNAL_ID, ASN_NUMBER, WAREHOUSE_ID, VENDOR_NAME, FUTURE_DATE, List.of(), null
        );

        assertThat(directValidator.isValid(null, context)).isTrue();
        assertThat(directValidator.isValid(nullUnits, context)).isTrue();
        assertThat(directValidator.isValid(nullContents, context)).isTrue();
        verifyNoInteractions(context);
    }

    @Test
    void validate_nestedHierarchyWhereIntermediateUnitHasNoDirectContent_isValid() {
        CreateAsnRequest request = new CreateAsnRequest(
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                VENDOR_NAME,
                FUTURE_DATE,
                List.of(
                        new CreateUnitRequest("PALLET", "PALLET-1", null),
                        new CreateUnitRequest("BOX", "BOX-1", "PALLET-1")
                ),
                List.of(new CreateContentRequest("BOX-1", "SKU-1", 10L))
        );

        Set<ConstraintViolation<CreateAsnRequest>> violations = validator.validate(request);

        assertThat(violations).isEmpty();
    }

    @Test
    void validate_contentReferencesMissingParentLpn_reportsViolationOnContentParentLpn() {
        CreateAsnRequest request = new CreateAsnRequest(
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                VENDOR_NAME,
                FUTURE_DATE,
                List.of(new CreateUnitRequest("PALLET", "PALLET-1", null)),
                List.of(
                        new CreateContentRequest("PALLET-1", "SKU-1", 5L),
                        new CreateContentRequest("GHOST-LPN", "SKU-2", 3L)
                )
        );

        Set<ConstraintViolation<CreateAsnRequest>> violations = validator.validate(request);

        assertThat(violations)
                .hasSize(1)
                .first()
                .satisfies(v -> {
                    assertThat(v.getPropertyPath()).hasToString("contents[1].parentLpn");
                    assertThat(v.getMessage()).contains("GHOST-LPN");
                });
    }

    @Test
    void validate_unitReferencesMissingParentLpn_reportsViolationOnUnitParentLpn() {
        CreateAsnRequest request = new CreateAsnRequest(
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                VENDOR_NAME,
                FUTURE_DATE,
                List.of(
                        new CreateUnitRequest("PALLET", "PALLET-1", null),
                        new CreateUnitRequest("BOX", "BOX-1", "MISSING-PALLET")
                ),
                List.of(
                        new CreateContentRequest("PALLET-1", "SKU-1", 5L),
                        new CreateContentRequest("BOX-1", "SKU-2", 3L)
                )
        );

        Set<ConstraintViolation<CreateAsnRequest>> violations = validator.validate(request);

        assertThat(violations)
                .hasSize(1)
                .first()
                .satisfies(v -> {
                    assertThat(v.getPropertyPath()).hasToString("unitRequests[1].parentLpn");
                    assertThat(v.getMessage()).contains("MISSING-PALLET");
                });
    }

    @Test
    void validate_emptyLeafUnit_reportsViolationOnLeafUnitLpn() {
        CreateAsnRequest request = new CreateAsnRequest(
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                VENDOR_NAME,
                FUTURE_DATE,
                List.of(
                        new CreateUnitRequest("PALLET", "PALLET-1", null),
                        new CreateUnitRequest("BOX", "EMPTY-BOX", "PALLET-1")
                ),
                List.of(new CreateContentRequest("PALLET-1", "SKU-1", 5L))
        );

        Set<ConstraintViolation<CreateAsnRequest>> violations = validator.validate(request);

        assertThat(violations)
                .hasSize(1)
                .first()
                .satisfies(v -> {
                    assertThat(v.getPropertyPath()).hasToString("unitRequests[1].lpn");
                    assertThat(v.getMessage()).contains("EMPTY-BOX");
                });
    }

    @Test
    void validate_noRootUnitAndTwoNodeCycle_reportsRootAndCycleViolations() {
        CreateAsnRequest request = new CreateAsnRequest(
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                VENDOR_NAME,
                FUTURE_DATE,
                List.of(
                        new CreateUnitRequest("BOX", "A", "B"),
                        new CreateUnitRequest("BOX", "B", "A")
                ),
                List.of(
                        new CreateContentRequest("A", "SKU-1", 1L),
                        new CreateContentRequest("B", "SKU-2", 2L)
                )
        );

        Set<ConstraintViolation<CreateAsnRequest>> violations = validator.validate(request);

        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder(
                        "unitRequests",
                        "unitRequests[0].parentLpn",
                        "unitRequests[1].parentLpn"
                );
    }

    @Test
    void validate_selfCycleAndCycleWithTail_flagsOnlyCyclicUnits() {
        CreateAsnRequest request = new CreateAsnRequest(
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                VENDOR_NAME,
                FUTURE_DATE,
                List.of(
                        new CreateUnitRequest("PALLET", "ROOT", null),
                        new CreateUnitRequest("BOX", "SELF", "SELF"),
                        new CreateUnitRequest("BOX", "TAIL", "C1"),
                        new CreateUnitRequest("BOX", "C1", "C2"),
                        new CreateUnitRequest("BOX", "C2", "C1")
                ),
                List.of(
                        new CreateContentRequest("ROOT", "SKU-1", 1L),
                        new CreateContentRequest("SELF", "SKU-2", 1L),
                        new CreateContentRequest("TAIL", "SKU-3", 1L),
                        new CreateContentRequest("C1", "SKU-4", 1L),
                        new CreateContentRequest("C2", "SKU-5", 1L)
                )
        );

        Set<ConstraintViolation<CreateAsnRequest>> violations = validator.validate(request);

        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder(
                        "unitRequests[1].parentLpn",
                        "unitRequests[3].parentLpn",
                        "unitRequests[4].parentLpn"
                );
    }

    @Test
    void isValid_nullContentAndUnitElements_returnsFalseWithoutThrowing() {
        ConstraintValidatorContext context = mock(ConstraintValidatorContext.class, RETURNS_DEEP_STUBS);
        CreateAsnRequest request = new CreateAsnRequest(
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                VENDOR_NAME,
                FUTURE_DATE,
                Arrays.asList(new CreateUnitRequest("PALLET", "PAL-1", null), null),
                Arrays.asList(new CreateContentRequest("PAL-1", "SKU-1", 1L), null)
        );

        boolean valid = directValidator.isValid(request, context);

        assertThat(valid).isFalse();
    }

    @Test
    void isValid_unitWithNullLpn_skipsDuplicateCheckAndValidatesSafely() {
        ConstraintValidatorContext context = mock(ConstraintValidatorContext.class, RETURNS_DEEP_STUBS);
        CreateAsnRequest request = new CreateAsnRequest(
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                VENDOR_NAME,
                FUTURE_DATE,
                List.of(
                        new CreateUnitRequest("PALLET", null, null),
                        new CreateUnitRequest("PALLET", null, null)
                ),
                List.of()
        );

        boolean valid = directValidator.isValid(request, context);

        assertThat(valid).isFalse();
    }
}
