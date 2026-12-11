package com.waregang.receivingservice.common;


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
