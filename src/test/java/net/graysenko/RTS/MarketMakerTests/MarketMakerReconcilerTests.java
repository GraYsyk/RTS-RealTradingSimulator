package net.graysenko.RTS.MarketMakerTests;

import net.graysenko.RTS.MarketMaker.MarketMakerReconciler;
import net.graysenko.RTS.MarketMaker.MarketMakerStrategy;
import net.graysenko.RTS.MarketMaker.Records.MarketMakerSettings;

import java.math.BigDecimal;

public class MarketMakerReconcilerTests {
    private MarketMakerReconciler reconciler;
    private MarketMakerStrategy strategy;
    private MarketMakerSettings settings = new MarketMakerSettings(3, BigDecimal.ONE, BigDecimal.TWO, new BigDecimal("0.01"));
}
