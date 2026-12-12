package com.waregang.receivingservice.modulith;

import com.waregang.receivingservice.ReceivingServiceApplication;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

    @Test
    void verifiesModularStructure() {
        ApplicationModules.of(ReceivingServiceApplication.class).verify();
    }
}
