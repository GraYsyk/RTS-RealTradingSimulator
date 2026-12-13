package net.graysenko.RTS.MarketMakerTests;

import net.graysenko.RTS.MarketMaker.BotRefillScheduler;
import net.graysenko.RTS.MarketMaker.Services.BotAccountService;
import net.graysenko.RTS.Persistent.Entities.Asset;
import net.graysenko.RTS.Persistent.Entities.User;
import net.graysenko.RTS.Persistent.Entities.Wallet;
import net.graysenko.RTS.PersistentTests.AbstractPersistentConfigurationHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

public class BotRefillSchedulerTest extends AbstractPersistentConfigurationHelper {

    private static final BigDecimal PRICE = new BigDecimal("50000");

    private BotRefillScheduler scheduler;
    private Asset asset;
    private User buyBot;
    private User sellBot;

    @BeforeEach
    void setUpScheduler() {
        // Bean is disabled in the test profile so -> creating it by hand
        scheduler = new BotRefillScheduler(botProperties, assetService, botAccountService);

        asset = setupTestingAsset();
        setupBotsForTestAsset(asset);

        buyBot = userService.findByEmail(BotAccountService.buyBotEmail(asset.getSymbol()));
        sellBot = userService.findByEmail(BotAccountService.sellBotEmail(asset.getSymbol()));
    }

    @Test
    void refillSymbolTopsUpDrainedBots() {
        drain(buyWallet(), "100", "2000");
        drain(sellWallet(), "0.001", "1");

        scheduler.refillSymbol(asset.getSymbol());

        Wallet buy = buyWallet();
        Wallet sell = sellWallet();
        assertThat(buy.getAvailable())
                .isEqualByComparingTo(botProperties.pointsBalance().subtract(new BigDecimal("2000")));
        assertThat(sell.getAvailable())
                .isEqualByComparingTo(coinTarget().subtract(BigDecimal.ONE));
        assertThat(buy.getLocked()).isEqualByComparingTo("2000");
        assertThat(sell.getLocked()).isEqualByComparingTo("1");
    }

    @Test
    void refillSymbolWithoutPriceChangesNothing() {
        drain(buyWallet(), "100", "0");
        drain(sellWallet(), "0.001", "0");
        fakePriceProvider.setPrice(null);

        assertThatNoException().isThrownBy(() -> scheduler.refillSymbol(asset.getSymbol()));

        assertThat(buyWallet().getAvailable()).isEqualByComparingTo("100");
        assertThat(sellWallet().getAvailable()).isEqualByComparingTo("0.001");
    }

    @Test
    void refillSkipsUnknownSymbol() {
        assertThatNoException().isThrownBy(() -> scheduler.refillSymbol("NOPE"));
    }

    @Test
    void refillLoopContinuesAfterBadSymbol() {
        // test profile: rts.bot.symbols=BTC,NOPE. BTC bots are created by BotInitializer on startup.
        assertThat(botProperties.symbols()).contains("BTC", "NOPE");

        User btcBuyBot = userService.findByEmail(BotAccountService.buyBotEmail("BTC"));
        Wallet btcBuy = findWalletByUserAndAsset(btcBuyBot, pointsAsset);
        // locked = 0 -> after refill the wallet is back to exactly pointsBalance,
        // so other tests that check the BTC bot (MarketMakerBotServiceTest) are not affected.
        drain(btcBuy, "100", "0");

        assertThatNoException().isThrownBy(() -> scheduler.refill());

        assertThat(findWalletByUserAndAsset(btcBuyBot, pointsAsset).getAvailable())
                .isEqualByComparingTo(botProperties.pointsBalance());
    }

    // ================================================================ helpers

    private Wallet buyWallet() {
        return findWalletByUserAndAsset(buyBot, pointsAsset);
    }

    private Wallet sellWallet() {
        return findWalletByUserAndAsset(sellBot, asset);
    }

    private void drain(Wallet wallet, String available, String locked) {
        wallet.setAvailable(new BigDecimal(available));
        wallet.setLocked(new BigDecimal(locked));
        walletService.save(wallet);
    }

    private BigDecimal coinTarget() {
        return botProperties.pointsBalance().divide(PRICE, 10, RoundingMode.DOWN);
    }
}