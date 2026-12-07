package net.graysenko.RTS.MarketMaker.Services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.graysenko.RTS.MarketMaker.PriceProvider;
import net.graysenko.RTS.MarketMaker.Records.BotRelated.BotAssetPair;
import net.graysenko.RTS.MarketMaker.Records.BotRelated.BotStatus;
import net.graysenko.RTS.MarketMaker.Records.Config.BotProperties;
import net.graysenko.RTS.MarketMaker.Records.BotRelated.CurrentAssetBotsStatus;
import net.graysenko.RTS.MatchingEngine.Enums.Side;
import net.graysenko.RTS.Persistent.Entities.Asset;
import net.graysenko.RTS.Persistent.Entities.User;
import net.graysenko.RTS.Persistent.Entities.Wallet;
import net.graysenko.RTS.Persistent.Services.AssetService;
import net.graysenko.RTS.Persistent.Services.UserService;
import net.graysenko.RTS.Persistent.Services.WalletService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor(onConstructor = @__(@Autowired))
public class BotAccountService {

    private final PriceProvider priceProvider;
    private final AssetService assetService;
    private final WalletService walletService;
    private final UserService userService;

    private final BotProperties botProperties;

    @Transactional
    public void createMarketBots(CurrentAssetBotsStatus currentAssetBotsStatus,
                                               Map<String, BigDecimal> assetPairs) {
        List<BotStatus> unexisting = currentAssetBotsStatus.unexisting();
        for (BotStatus bot : unexisting) {

            if (bot.side().equals(Side.BUY)) {
                User marketBot = new User(buyBotEmail(bot.asset().getSymbol()), "buyBot");
                userService.registerUser(marketBot);

                walletService.save(new Wallet(marketBot, assetService.getDefaultAsset(), botProperties.pointsBalance()));
            } else if (bot.side().equals(Side.SELL)) {
                User marketBot = new User(sellBotEmail(bot.asset().getSymbol()), "sellBot");

                if (assetPairs.get(bot.asset().getSymbol()) == null){
                    log.error("No price found for Asset {}! Price provider might be offline! Skipping..",
                            bot.asset().getSymbol());
                    continue;
                }

                BigDecimal price = assetPairs.get(bot.asset().getSymbol());
                if (price.compareTo(BigDecimal.ZERO) <= 0) {
                    log.warn("Bot {} has illegal price set! Skipping..", bot);
                    continue;
                }
                BigDecimal coinAmount = botProperties.pointsBalance().divide(price, 10, RoundingMode.DOWN);

                userService.registerUser(marketBot);
                walletService.save(new Wallet(marketBot, bot.asset(), coinAmount));
            }
        }
    }

    @Transactional
    public void refillBotsWallets(List<BotAssetPair> botList) {
        for (BotAssetPair botPair : botList) {
            Wallet buyWallet = walletService.findByUserAndAsset(botPair.buyBot(), assetService.getDefaultAsset());
            Wallet sellWallet = walletService.findByUserAndAsset(botPair.sellBot(), botPair.asset());

            BigDecimal buyThreshold = botProperties.quantity().multiply(BigDecimal.TWO)
                    .multiply(botPair.price())
                    .multiply(BigDecimal.valueOf(botProperties.levels()));

            BigDecimal sellThreshold = botProperties.quantity()
                    .multiply(BigDecimal.TWO)
                    .multiply(BigDecimal.valueOf(botProperties.levels()));

            BigDecimal coinTarget = botProperties.pointsBalance().divide(botPair.price(), 10, RoundingMode.DOWN);

            topUp(buyWallet, buyThreshold, botProperties.pointsBalance());
            topUp(sellWallet, sellThreshold, coinTarget);
        }
    }

    public Map<String, BigDecimal> getPricesForAssets(List<Asset> assets) {
        Map<String, BigDecimal> result = new HashMap<>();
        for (Asset asset : assets) {
            BigDecimal price = priceProvider.getPriceForAsset(asset.getSymbol()).orElse(null);
            if (price == null) continue;
            result.put(asset.getSymbol(), price);
        }
        return result;
    }

    @Transactional(readOnly = true)
    public CurrentAssetBotsStatus ensureExistingBotPairs(List<Asset> assets) {
        List<BotStatus> existing = new ArrayList<>();
        List<BotStatus> unexisting = new ArrayList<>();

        for (Asset asset : assets) {
            User buyBot = userService.findByEmail(buyBotEmail(asset.getSymbol()));
            User sellBot = userService.findByEmail(sellBotEmail(asset.getSymbol()));

            if (buyBot == null) {
                unexisting.add(new BotStatus(asset, Side.BUY));
            } else {
                existing.add(new BotStatus(asset, Side.BUY));
            }

            if (sellBot == null) {
                unexisting.add(new BotStatus(asset, Side.SELL));
            } else {
                existing.add(new BotStatus(asset, Side.SELL));
            }
        }
        return new CurrentAssetBotsStatus(existing, unexisting);
    }

    @Transactional(readOnly = true)
    public List<BotAssetPair> getBotPairs(Map<String, BigDecimal> pricePairs) {
        List<BotAssetPair> botPairs = new ArrayList<>();
        for (var pair : pricePairs.entrySet()) {

            Asset asset = assetService.findAssetBySymbol(pair.getKey());

            User buyBot = userService.findByEmail(buyBotEmail(pair.getKey()));
            User sellBot = userService.findByEmail(sellBotEmail(pair.getKey()));

            if (buyBot == null || sellBot == null) {
                log.error("Unable to get bots for Asset: {}", pair.getKey());
                continue;
            }

            BotAssetPair botAssetPair = new BotAssetPair(buyBot, sellBot, asset, pair.getValue());
            botPairs.add(botAssetPair);
        }
        return botPairs;
    }

    private void topUp(Wallet wallet, BigDecimal threshold, BigDecimal target) {
        if (threshold.compareTo(wallet.getAvailable()) > 0) {
            BigDecimal creditsNeeded = target.subtract(wallet.getAvailable().add(wallet.getLocked()));
            if (creditsNeeded.signum() <= 0) {
                log.warn("BotWalletRefill: Credits needed for bot wallet with ID: {}, are lower or equal 0!", wallet.getId());
                return;
            }
            wallet.setAvailable(creditsNeeded.add(wallet.getAvailable()));
            walletService.save(wallet);

            log.info("BotWalletRefill: Wallet with ID {} was successfully refilled by {}"
                    , wallet.getId(), creditsNeeded);
        }
    }

    public static String buyBotEmail(String symbol) {
        return "buy-"+symbol.toLowerCase()+"@rts.local";
    }
    public static String sellBotEmail(String symbol) {
        return "sell-"+symbol.toLowerCase()+"@rts.local";
    }
}