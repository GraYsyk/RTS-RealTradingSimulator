package net.graysenko.RTS.MarketMaker.Records.BotRelated;

import net.graysenko.RTS.Persistent.Entities.Asset;
import net.graysenko.RTS.Persistent.Entities.User;

import java.math.BigDecimal;

public record BotAssetPair(User buyBot, User sellBot, Asset asset, BigDecimal price) {
}
