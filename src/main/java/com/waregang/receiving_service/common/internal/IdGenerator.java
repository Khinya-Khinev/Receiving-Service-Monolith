package com.waregang.receiving_service.common.internal;


import com.fasterxml.uuid.Generators;
import com.fasterxml.uuid.NoArgGenerator;
import lombok.experimental.UtilityClass;

import java.util.UUID;

@UtilityClass
public class IdGenerator {
    private static final NoArgGenerator v7Generator = Generators.timeBasedEpochGenerator();

    public static UUID generate() {
        return v7Generator.generate();
    }
}
