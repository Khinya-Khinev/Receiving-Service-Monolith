package com.waregang.receivingservice.common.dataintegrityexceptions;

import com.khinya.exceptionhandling.application.ErrorCode;

import java.util.Map;

@FunctionalInterface
public interface ConstraintErrorMapping {

    Map<String, ErrorCode> constraintErrorCodes();
}
