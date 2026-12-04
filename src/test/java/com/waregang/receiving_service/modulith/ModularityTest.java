package com.waregang.receiving_service.modulith;

import com.waregang.receiving_service.ReceivingServiceApplication;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

    @Test
    void verifiesModularStructure() {
        ApplicationModules.of(ReceivingServiceApplication.class).verify();
    }
}
