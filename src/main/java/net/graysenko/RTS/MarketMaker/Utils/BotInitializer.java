package net.graysenko.RTS.MarketMaker.Utils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.graysenko.RTS.MarketMaker.Records.BotRelated.CurrentAssetBotsStatus;
import net.graysenko.RTS.MarketMaker.Records.Config.BotProperties;
import net.graysenko.RTS.MarketMaker.Services.BotAccountService;
import net.graysenko.RTS.Persistent.Entities.Asset;
import net.graysenko.RTS.Persistent.Enums.AssetStatus;
import net.graysenko.RTS.Persistent.Services.AssetService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Order(2)
@Component
@RequiredArgsConstructor(onConstructor = @__(@Autowired))
public class BotInitializer implements CommandLineRunner {

    private final AssetService assetService;
    private final BotProperties botProperties;
    private final BotAccountService botAccountService;

    @Override
    public void run(String... args) throws Exception {
        Map<String, BigDecimal> currentPrices;
        List<Asset> assets = getCurrentAssets(botProperties.symbols());

        CurrentAssetBotsStatus currentAssetBotsStatus = botAccountService.ensureExistingBotPairs(assets);

        if (!currentAssetBotsStatus.unexisting().isEmpty()) {
            currentPrices = botAccountService.getPricesForAssets(assets);
            botAccountService.createMarketBots(currentAssetBotsStatus, currentPrices);
        }
    }

    private List<Asset> getCurrentAssets(List<String> symbols) {
        List<Asset> result = new ArrayList<>();
        for (String symbol: symbols) {
            Asset asset = assetService.findAssetBySymbol(symbol);

            if (asset == null) {
                log.warn("BotInitializer: Required BOT asset with symbol {}, was not found! Please check required assets status!"
                        , symbol);
                continue;
            } else if(!asset.getStatus().equals(AssetStatus.APPROVED)){
                log.warn("BotInitializer: Required BOT asset with symbol {}, isn't approved. Please check required assets status!"
                        , symbol);
                continue;
            }
            result.add(asset);
        }
        return result;
    }
}
