package net.graysenko.RTS.MarketMakerTests;

import net.graysenko.RTS.MarketMaker.MarketMakerBot;
import net.graysenko.RTS.MarketMaker.MarketMakerReconciler;
import net.graysenko.RTS.MarketMaker.MarketMakerStrategy;
import net.graysenko.RTS.MarketMaker.Records.BotRelated.Order.BotOrderSpec;
import net.graysenko.RTS.MarketMaker.Records.LevelKey;
import net.graysenko.RTS.MarketMaker.Services.BotAccountService;
import net.graysenko.RTS.MatchingEngine.Enums.OrderType;
import net.graysenko.RTS.MatchingEngine.Enums.Side;
import net.graysenko.RTS.MatchingEngine.Enums.Status;
import net.graysenko.RTS.Persistent.Entities.Asset;
import net.graysenko.RTS.Persistent.Entities.OrderEntity;
import net.graysenko.RTS.Persistent.Entities.User;
import net.graysenko.RTS.PersistentTests.AbstractPersistentConfigurationHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

public class MarketBotTickTest extends AbstractPersistentConfigurationHelper {

    private static final BigDecimal START_PRICE = new BigDecimal("50000");

    private final MarketMakerStrategy strategy = new MarketMakerStrategy();

    private MarketMakerBot bot;
    private Asset asset;
    private User buyBot;
    private User sellBot;

    @BeforeEach
    void setUpBot() {
        // The bean doesn't exist in the test profile (rts.bot.enabled=false),
        // so the bot is created by hand -> @Scheduled never fires on its own.
        bot = new MarketMakerBot(
                botProperties,
                fakePriceProvider,
                strategy,
                new MarketMakerReconciler(),
                orderRepository,
                orderService,
                userService,
                assetService);

        // A fresh asset per test -> orders of other tests never get in the way.
        asset = setupTestingAsset();
        setupBotsForTestAsset(asset);

        buyBot = userService.findByEmail(BotAccountService.buyBotEmail(asset.getSymbol()));
        sellBot = userService.findByEmail(BotAccountService.sellBotEmail(asset.getSymbol()));
    }

    @Test
    void firstTickPlacesFullLadder() {
        bot.tickSymbol(asset.getSymbol());

        List<OrderEntity> open = openBotOrders();

        assertThat(open).hasSize(botProperties.levels() * 2);
        assertThat(toLevels(toSpecs(open))).isEqualTo(toLevels(ladder(START_PRICE)));

        for (OrderEntity order : open) {
            if (order.getSide() == Side.BUY) {
                assertThat(order.getUser().getId()).isEqualTo(buyBot.getId());
                assertThat(order.getPrice()).isLessThan(START_PRICE);
            } else {
                assertThat(order.getUser().getId()).isEqualTo(sellBot.getId());
                assertThat(order.getPrice()).isGreaterThan(START_PRICE);
            }
            assertThat(order.getOrderType()).isEqualTo(OrderType.LIMIT);
        }
    }

    @Test
    void secondTickWithSamePriceChangesNothing() {
        bot.tickSymbol(asset.getSymbol());
        Set<Long> idsBefore = ids(openBotOrders());

        bot.tickSymbol(asset.getSymbol());

        assertThat(ids(openBotOrders())).isEqualTo(idsBefore);
        assertThat(cancelledBotOrders()).isEmpty();
    }

    @Test
    void priceMoveShiftsLadder() {
        BigDecimal newPrice = new BigDecimal("50050");

        bot.tickSymbol(asset.getSymbol());
        List<OrderEntity> oldOpen = openBotOrders();
        Set<LevelKey> oldLevels = toLevels(ladder(START_PRICE));
        Set<LevelKey> newLevels = toLevels(ladder(newPrice));

        // Guard: if the ladders were equal this test would pass for nothing.
        assertThat(newLevels).isNotEqualTo(oldLevels);

        fakePriceProvider.setPrice(newPrice);
        bot.tickSymbol(asset.getSymbol());

        List<OrderEntity> newOpen = openBotOrders();
        assertThat(newOpen).hasSize(botProperties.levels() * 2);
        assertThat(toLevels(toSpecs(newOpen))).isEqualTo(newLevels);

        // Levels present in both ladders must keep the very same order.
        Set<LevelKey> common = new HashSet<>(oldLevels);
        common.retainAll(newLevels);
        Set<Long> oldIdsOnCommonLevels = oldOpen.stream()
                .filter(o -> common.contains(levelOf(o)))
                .map(OrderEntity::getId)
                .collect(Collectors.toSet());
        assertThat(ids(newOpen)).containsAll(oldIdsOnCommonLevels);

        // Everything that dropped out of the ladder is cancelled - and nothing else.
        Set<LevelKey> dropped = new HashSet<>(oldLevels);
        dropped.removeAll(newLevels);
        List<OrderEntity> cancelled = cancelledBotOrders();
        assertThat(cancelled).hasSize(dropped.size());
        assertThat(toLevels(toSpecs(cancelled))).isEqualTo(dropped);
    }

    @Test
    void noPriceKeepsOrdersUntouched() {
        bot.tickSymbol(asset.getSymbol());
        Set<Long> idsBefore = ids(openBotOrders());

        fakePriceProvider.setPrice(null);
        assertThatNoException().isThrownBy(() -> bot.tickSymbol(asset.getSymbol()));

        assertThat(ids(openBotOrders())).isEqualTo(idsBefore);
        assertThat(cancelledBotOrders()).isEmpty();
    }

    @Test
    void noPriceOnFirstTickPlacesNothing() {
        fakePriceProvider.setPrice(null);

        assertThatNoException().isThrownBy(() -> bot.tickSymbol(asset.getSymbol()));

        assertThat(openBotOrders()).isEmpty();
    }

    @Test
    void filledLevelIsReplacedOnNextTick() {
        bot.tickSymbol(asset.getSymbol());
        OrderEntity bestSell = bestBotSell();

        User user = createUserWithPoints(new BigDecimal("100000"));
        OrderEntity userOrder = orderService.placeOrder(
                user, asset, Side.BUY, OrderType.LIMIT,
                bestSell.getPrice(), botProperties.quantity());

        assertThat(fetchFreshOrderEntity(userOrder).getStatus()).isEqualTo(Status.FILLED);
        assertThat(fetchFreshOrderEntity(bestSell).getStatus()).isEqualTo(Status.FILLED);
        assertThat(openBotOrders()).hasSize(botProperties.levels() * 2 - 1);

        bot.tickSymbol(asset.getSymbol());

        List<OrderEntity> open = openBotOrders();
        assertThat(open).hasSize(botProperties.levels() * 2);
        assertThat(toLevels(toSpecs(open))).isEqualTo(toLevels(ladder(START_PRICE)));

        OrderEntity replacement = open.stream()
                .filter(o -> levelOf(o).equals(levelOf(bestSell)))
                .findFirst()
                .orElseThrow();
        assertThat(replacement.getId()).isNotEqualTo(bestSell.getId());
        assertThat(replacement.getStatus()).isEqualTo(Status.OPEN);
    }

    @Test
    void partiallyFilledOrderIsKept() {
        bot.tickSymbol(asset.getSymbol());
        OrderEntity bestSell = bestBotSell();
        BigDecimal half = botProperties.quantity().divide(BigDecimal.TWO);

        User user = createUserWithPoints(new BigDecimal("100000"));
        orderService.placeOrder(user, asset, Side.BUY, OrderType.LIMIT, bestSell.getPrice(), half);

        OrderEntity partial = fetchFreshOrderEntity(bestSell);
        assertThat(partial.getStatus()).isEqualTo(Status.PARTIALLY_FILLED);
        assertThat(partial.getRemainingQuantity()).isEqualByComparingTo(half);

        bot.tickSymbol(asset.getSymbol());

        // Reconcile compares (side, price) only - quantity is ignored on purpose.
        OrderEntity after = fetchFreshOrderEntity(bestSell);
        assertThat(after.getStatus()).isEqualTo(Status.PARTIALLY_FILLED);
        assertThat(ids(openBotOrders())).contains(bestSell.getId());
        assertThat(openBotOrders()).hasSize(botProperties.levels() * 2);
        assertThat(cancelledBotOrders()).isEmpty();
    }

    @Test
    void duplicateLevelIsCancelled() {
        bot.tickSymbol(asset.getSymbol());
        OrderEntity someBuy = openBotOrders().stream()
                .filter(o -> o.getSide() == Side.BUY)
                .findFirst()
                .orElseThrow();

        orderService.placeOrder(buyBot, asset, Side.BUY, OrderType.LIMIT,
                someBuy.getPrice(), botProperties.quantity());
        assertThat(openBotOrders()).hasSize(botProperties.levels() * 2 + 1);

        bot.tickSymbol(asset.getSymbol());

        List<OrderEntity> open = openBotOrders();
        assertThat(open).hasSize(botProperties.levels() * 2);
        assertThat(open.stream().filter(o -> levelOf(o).equals(levelOf(someBuy)))).hasSize(1);

        List<OrderEntity> cancelled = cancelledBotOrders();
        assertThat(cancelled).hasSize(1);
        assertThat(levelOf(cancelled.getFirst())).isEqualTo(levelOf(someBuy));
    }

    @Test
    void foreignOrdersAreIgnored() {
        User user = createUserWithPoints(new BigDecimal("100000"));
        OrderEntity userOrder = orderService.placeOrder(
                user, asset, Side.BUY, OrderType.LIMIT,
                new BigDecimal("40000"), botProperties.quantity());

        bot.tickSymbol(asset.getSymbol());
        bot.tickSymbol(asset.getSymbol());

        assertThat(fetchFreshOrderEntity(userOrder).getStatus()).isEqualTo(Status.OPEN);
        List<OrderEntity> open = openBotOrders();
        assertThat(open).hasSize(botProperties.levels() * 2);
        assertThat(ids(open)).doesNotContain(userOrder.getId());
    }

    @Test
    void missingBotsOrAssetDoNotThrow() {
        Asset withoutBots = setupTestingAsset();

        assertThatNoException().isThrownBy(() -> bot.tickSymbol(withoutBots.getSymbol()));
        assertThatNoException().isThrownBy(() -> bot.tickSymbol("NOPE"));

        assertThat(orderRepository.findByAsset_IdAndStatusIn(
                withoutBots.getId(), List.of(Status.OPEN, Status.PARTIALLY_FILLED))).isEmpty();
    }

    // ================================================================ helpers

    private List<BotOrderSpec> ladder(BigDecimal price) {
        return strategy.buildLadder(price, botProperties.toSettings());
    }

    private List<OrderEntity> openBotOrders() {
        return botOrdersWithStatus(List.of(Status.OPEN, Status.PARTIALLY_FILLED));
    }

    private List<OrderEntity> cancelledBotOrders() {
        return botOrdersWithStatus(List.of(Status.CANCELLED));
    }

    private List<OrderEntity> botOrdersWithStatus(List<Status> statuses) {
        return orderRepository.findByUserInAndAsset_IdAndStatusIn(
                List.of(buyBot, sellBot), asset.getId(), statuses);
    }

    private OrderEntity bestBotSell() {
        return openBotOrders().stream()
                .filter(o -> o.getSide() == Side.SELL)
                .min(Comparator.comparing(OrderEntity::getPrice))
                .orElseThrow();
    }

    private Set<Long> ids(List<OrderEntity> orders) {
        return orders.stream().map(OrderEntity::getId).collect(Collectors.toSet());
    }

    private LevelKey levelOf(OrderEntity order) {
        return new LevelKey(order.getSide(), order.getPrice().setScale(2));
    }

    private Set<LevelKey> toLevels(List<BotOrderSpec> orderSpecs) {
        return orderSpecs.stream()
                .map(spec -> new LevelKey(spec.side(), spec.price().setScale(2)))
                .collect(Collectors.toSet());
    }

    private List<BotOrderSpec> toSpecs(List<OrderEntity> orderEntities) {
        return orderEntities.stream()
                .map(order -> new BotOrderSpec(
                        order.getSide(),
                        order.getPrice(),
                        order.getRemainingQuantity()
                )).toList();
    }
}