package net.graysenko.RTS.MarketMaker.Records.Config;

import java.math.BigDecimal;

public record MarketMakerSettings(int levels, BigDecimal gridStepPercent, BigDecimal zonePercent, BigDecimal quantity) {
    public MarketMakerSettings {
        if(levels <= 0) throw new IllegalArgumentException("levels must be positive");
        if(gridStepPercent == null || gridStepPercent.signum() <= 0) throw new IllegalArgumentException("grid step percent must be positive");
        if(zonePercent == null || zonePercent.signum() <= 0) throw new IllegalArgumentException("zone percent must be positive");
        if(quantity == null || quantity.signum() <= 0) throw new IllegalArgumentException("quantity must be positive");
    }
}
