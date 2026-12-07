package net.graysenko.RTS.MarketMaker.Records;

import net.graysenko.RTS.MarketMaker.Records.BotRelated.Order.BotOrderSpec;
import net.graysenko.RTS.MatchingEngine.Enums.Side;

import java.math.BigDecimal;

public record LevelKey(Side side, BigDecimal price) {
    public static LevelKey of(BotOrderSpec spec) {
        return new LevelKey(spec.side(), spec.price());
    }
}