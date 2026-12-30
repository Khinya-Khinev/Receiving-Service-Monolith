package com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure;

import com.khinya.exceptionhandling.application.ErrorCode;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AsnErrorCode;
import com.waregang.receivingservice.common.dataintegrityexceptions.ConstraintErrorMapping;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
class AsnConstraintErrorMapping implements ConstraintErrorMapping {

    private static final Map<String, ErrorCode> MAPPINGS = Map.of(
            "uq_asn_asn_number", AsnErrorCode.ASN_NUMBER_ALREADY_EXISTS,
            "uq_asn_external_id", AsnErrorCode.ASN_EXTERNAL_ID_ALREADY_EXISTS,
            "uq_handling_units_asn_lpn", AsnErrorCode.LPN_ALREADY_EXISTS
    );

    @Override
    public Map<String, ErrorCode> constraintErrorCodes() {
        return MAPPINGS;
    }
}
