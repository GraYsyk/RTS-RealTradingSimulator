package net.graysenko.RTS.MarketMaker.Records.BotRelated;

import net.graysenko.RTS.MatchingEngine.Enums.Side;
import net.graysenko.RTS.Persistent.Entities.Asset;

public record BotStatus(Asset asset, Side side) {
}
