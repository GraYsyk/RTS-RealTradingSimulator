package net.graysenko.RTS.MarketMaker.Records.BotRelated;

import java.util.List;

public record CurrentAssetBotsStatus(List<BotStatus> existing, List<BotStatus> unexisting) {
}
