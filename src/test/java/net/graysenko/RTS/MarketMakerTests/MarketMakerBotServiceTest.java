package net.graysenko.RTS.MarketMakerTests;

import net.graysenko.RTS.MarketMaker.Records.BotRelated.BotAssetPair;
import net.graysenko.RTS.MarketMaker.Services.BotAccountService;
import net.graysenko.RTS.Persistent.Entities.Asset;
import net.graysenko.RTS.Persistent.Entities.User;
import net.graysenko.RTS.Persistent.Entities.Wallet;
import net.graysenko.RTS.PersistentTests.AbstractPersistentConfigurationHelper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

public class MarketMakerBotServiceTest extends AbstractPersistentConfigurationHelper {

    @Test
    public void startUpCreatesBots() {
        Asset asset = assetService.findAssetBySymbol("BTC");

        User buyBot = userService.findByEmail(BotAccountService.buyBotEmail("BTC"));
        User sellBot = userService.findByEmail(BotAccountService.sellBotEmail("BTC"));

        Wallet buyWallet = findWalletByUserAndAsset(buyBot, assetService.getDefaultAsset());
        Wallet sellWallet = findWalletByUserAndAsset(sellBot, asset);

        assertThat(buyWallet.getAvailable()).isEqualByComparingTo(botProperties.pointsBalance());
        assertThat(sellWallet.getAvailable()).isEqualByComparingTo(new BigDecimal("200"));
    }

    @Test
    public void repeatedInitializationDoesNotAffect() throws Exception {
        Asset asset = assetService.findAssetBySymbol("BTC");

        User buyBot = userService.findByEmail(BotAccountService.buyBotEmail(asset.getSymbol()));
        User sellBot = userService.findByEmail(BotAccountService.sellBotEmail(asset.getSymbol()));

        long before = userRepository.count();

        Wallet buyWallet = findWalletByUserAndAsset(buyBot, assetService.getDefaultAsset());
        Wallet sellWallet = findWalletByUserAndAsset(sellBot, asset);

        assertThat(buyWallet.getAvailable()).isEqualByComparingTo(botProperties.pointsBalance());
        assertThat(sellWallet.getAvailable()).isEqualByComparingTo(new BigDecimal("200"));

        botInitializer.run();
        buyWallet = findWalletByUserAndAsset(buyBot, assetService.getDefaultAsset());
        sellWallet = findWalletByUserAndAsset(sellBot, asset);

        assertThat(buyWallet.getAvailable()).isEqualByComparingTo(botProperties.pointsBalance());
        assertThat(sellWallet.getAvailable()).isEqualByComparingTo(new BigDecimal("200"));

        assertThat(userRepository.count()).isEqualTo(before);
    }

    @Test
    public void handlesNoPrice() {
        Asset asset = setupTestingAsset();

        fakePriceProvider.setPrice(null);

        botAccountService.createMarketBots(
                botAccountService.ensureExistingBotPairs(List.of(asset))
                , botAccountService.getPricesForAssets(List.of(asset)));

        assertThat(userService.findByEmail(BotAccountService.sellBotEmail(asset.getSymbol()))).isNull();
        assertThat(userService.findByEmail(BotAccountService.buyBotEmail(asset.getSymbol()))).isNotNull();
    }

    @Test
    public void refillHandlesAllBalanceCases() {
        Asset asset = setupTestingAsset();
        setupBotsForTestAsset(asset);
        Map<String, BigDecimal> pricePair = botAccountService.getPricesForAssets(List.of(asset));
        List<BotAssetPair> botPairs = botAccountService.getBotPairs(pricePair);

        User buyBot = userService.findByEmail(BotAccountService.buyBotEmail(asset.getSymbol()));
        User sellBot = userService.findByEmail(BotAccountService.sellBotEmail(asset.getSymbol()));

        Wallet buyWallet = findWalletByUserAndAsset(buyBot, assetService.getDefaultAsset());
        Wallet sellWallet = findWalletByUserAndAsset(sellBot, asset);

        assertThat(buyWallet.getAvailable()).isEqualByComparingTo(botProperties.pointsBalance());
        assertThat(sellWallet.getAvailable()).isEqualByComparingTo(new BigDecimal("200"));

        botAccountService.refillBotsWallets(botPairs);
        buyWallet = findWalletByUserAndAsset(buyBot, assetService.getDefaultAsset());
        sellWallet = findWalletByUserAndAsset(sellBot, asset);

        assertThat(buyWallet.getAvailable()).isEqualByComparingTo(botProperties.pointsBalance());
        assertThat(sellWallet.getAvailable()).isEqualByComparingTo(new BigDecimal("200"));

        buyWallet.setAvailable(new BigDecimal("200"));
        buyWallet.setLocked(new BigDecimal("2000"));
        sellWallet.setAvailable(new BigDecimal("0.005"));
        sellWallet.setLocked(new BigDecimal("1"));

        walletService.save(buyWallet);
        walletService.save(sellWallet);

        botAccountService.refillBotsWallets(botPairs);
        buyWallet = findWalletByUserAndAsset(buyBot, assetService.getDefaultAsset());
        sellWallet = findWalletByUserAndAsset(sellBot, asset);

        assertThat(buyWallet.getAvailable())
                .isEqualByComparingTo(
                        botProperties.pointsBalance()
                                .subtract(new BigDecimal("2000")));

        assertThat(sellWallet.getAvailable())
                .isEqualByComparingTo(new BigDecimal("200").subtract(BigDecimal.ONE));

        assertThat(buyWallet.getLocked()).isEqualByComparingTo("2000");
        assertThat(sellWallet.getLocked()).isEqualByComparingTo("1");
    }

    @Test
    public void handlesUnexistingSymbol() {
        // For this test you need to add unexisting symbol to applicaton-test.properties -> rts.bot.symbols
        // This test ensures that unexisting symbols from:
        // botProperties.getSymbols() -> getCurrentAssets(), will not crush the app.
        // Please do not modify real application.properties for this test.
        assertThat(botProperties.symbols()).contains("NOPE");

        assertThat(userService.findByEmail(BotAccountService.buyBotEmail("NOPE"))).isNull();
    }
}
