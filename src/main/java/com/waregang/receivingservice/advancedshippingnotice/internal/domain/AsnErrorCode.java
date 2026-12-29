package com.waregang.receivingservice.advancedshippingnotice.internal.domain;

import com.khinya.exceptionhandling.application.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum AsnErrorCode implements ErrorCode {

    ASN_NOT_FOUND(HttpStatus.NOT_FOUND, "asn.not-found"),
    HANDLING_UNIT_NOT_FOUND(HttpStatus.NOT_FOUND, "asn.handling-unit-not-found"),
    PARENT_LPN_MISSING(HttpStatus.BAD_REQUEST, "asn.parent-lpn-missing"),
    INVALID_STATE(HttpStatus.CONFLICT, "asn.illegal-state"),
    WAREHOUSE_MISMATCH(HttpStatus.FORBIDDEN, "asn.warehouse-mismatch"),

    LPN_NOT_IN_ASN(HttpStatus.CONFLICT, "asn.lpn-not-in-asn"),
    SKU_NOT_IN_ASN(HttpStatus.CONFLICT, "asn.sku-not-in-asn"),

    ASN_NUMBER_ALREADY_EXISTS(HttpStatus.CONFLICT, "asn.number-already-exists"),
    ASN_EXTERNAL_ID_ALREADY_EXISTS(HttpStatus.CONFLICT, "asn.external-id-already-exists"),
    LPN_ALREADY_EXISTS(HttpStatus.CONFLICT, "asn.lpn-already-exists");

    private final HttpStatus httpStatus;
    private final String code;
}
