package net.graysenko.RTS.MarketMaker;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.graysenko.RTS.MarketMaker.Records.BotRelated.BotAssetPair;
import net.graysenko.RTS.MarketMaker.Records.Config.BotProperties;
import net.graysenko.RTS.MarketMaker.Services.BotAccountService;
import net.graysenko.RTS.Persistent.Entities.Asset;
import net.graysenko.RTS.Persistent.Services.AssetService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Component
@Slf4j
@RequiredArgsConstructor(onConstructor = @__(@Autowired))
@ConditionalOnProperty(prefix = "rts.bot", name = "enabled", havingValue = "true")
public class BotRefillScheduler {

    private final BotProperties botProperties;
    private final AssetService assetService;
    private final BotAccountService botAccountService;

    @Scheduled(fixedDelayString = "${rts.bot.refill-interval}")
    public void refill() {
        for (String symbol : botProperties.symbols()) {
            try {
                refillSymbol(symbol);
            } catch (Exception e) {
                log.error("BotRefillScheduler: Error while refilling BOTs balances for {}",
                        symbol, e);
            }
        }
    }

    public void refillSymbol(String symbol) {
        Asset asset = assetService.findApprovedAsset(symbol);
        if (asset == null) {
            log.warn("BotRefillScheduler: Unable to find approved asset for {}", symbol);
            return;
        }
        Map<String, BigDecimal> prices = botAccountService.getPricesForAssets(List.of(asset));
        if (prices.isEmpty()) {
            log.warn("BotRefillScheduler: No price was found for {}! Please check your price provider or allowed Assets list!", symbol);
            return;
        }
        List<BotAssetPair> botPairs = botAccountService.getBotPairs(prices);
        botAccountService.refillBotsWallets(botPairs);
    }
}
