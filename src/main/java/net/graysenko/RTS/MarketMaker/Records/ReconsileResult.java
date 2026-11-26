package net.graysenko.RTS.MarketMaker.Records;

import java.util.List;

public record ReconsileResult(List<FullBotOrderSpec> toCancel, List<BotOrderSpec> toPlace) {
}
