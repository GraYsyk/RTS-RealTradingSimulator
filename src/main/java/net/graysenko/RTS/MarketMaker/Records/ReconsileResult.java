package net.graysenko.RTS.MarketMaker.Records;

import net.graysenko.RTS.MarketMaker.Records.BotRelated.Order.BotOrderSpec;
import net.graysenko.RTS.MarketMaker.Records.BotRelated.Order.FullBotOrderSpec;

import java.util.List;

public record ReconsileResult(List<FullBotOrderSpec> toCancel, List<BotOrderSpec> toPlace) {
}
