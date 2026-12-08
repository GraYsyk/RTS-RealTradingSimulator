package net.graysenko.RTS.MarketMakerTests.Util;

import net.graysenko.RTS.MarketMaker.PriceProvider;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

public class FakePriceProvider implements PriceProvider {

    private final AtomicReference<BigDecimal> price = new AtomicReference<>(new BigDecimal("50000"));

    @Override
    public Optional<BigDecimal> getPriceForAsset(String symbol) {
        return Optional.ofNullable(price.get());
    }

    public void setPrice(BigDecimal price) {
        this.price.set(price);
    }

    public void reset() {
        this.price.set(new BigDecimal("50000"));
    }
}
