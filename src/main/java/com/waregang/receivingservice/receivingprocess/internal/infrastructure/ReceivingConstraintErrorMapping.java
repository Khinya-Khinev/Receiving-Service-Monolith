package com.waregang.receivingservice.receivingprocess.internal.infrastructure;

import com.khinya.exceptionhandling.application.ErrorCode;
import com.waregang.receivingservice.common.dataintegrityexceptions.ConstraintErrorMapping;
import com.waregang.receivingservice.receivingprocess.internal.domain.ReceivingErrorCode;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
class ReceivingConstraintErrorMapping implements ConstraintErrorMapping {

    private static final Map<String, ErrorCode> MAPPINGS = Map.of(
            "uq_worker_active_session", ReceivingErrorCode.WORKER_ALREADY_JOINED,
            "uq_receipt_lpn", ReceivingErrorCode.LPN_ALREADY_SCANNED
    );

    @Override
    public Map<String, ErrorCode> constraintErrorCodes() {
        return MAPPINGS;
    }
}
