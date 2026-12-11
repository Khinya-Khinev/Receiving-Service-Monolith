package com.waregang.receivingservice.seed;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.seed")
public class DevSeedProperties {

    private boolean enabled = true;
    private boolean reset = false;
    private int asns = 20;
    private int unitsPerAsn = 1000;
    private int contentsPerAsn = 10000;
    private int receipts = 0;
    private int users = 20;
    private int skus = 500;
    private List<String> warehouses = List.of("0", "1");
    private long seed = 42L;
}
