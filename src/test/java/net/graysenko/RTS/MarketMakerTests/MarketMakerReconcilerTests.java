package net.graysenko.RTS.MarketMakerTests;

import net.graysenko.RTS.MarketMaker.MarketMakerReconciler;
import net.graysenko.RTS.MarketMaker.MarketMakerStrategy;
import net.graysenko.RTS.MarketMaker.Records.BotRelated.Order.BotOrderSpec;
import net.graysenko.RTS.MarketMaker.Records.BotRelated.Order.FullBotOrderSpec;
import net.graysenko.RTS.MarketMaker.Records.Config.MarketMakerSettings;
import net.graysenko.RTS.MarketMaker.Records.ReconsileResult;
import net.graysenko.RTS.MatchingEngine.Enums.Side;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class MarketMakerReconcilerTests {
    private MarketMakerReconciler reconciler = new MarketMakerReconciler();
    private MarketMakerStrategy strategy = new MarketMakerStrategy();
    private MarketMakerSettings settings = new MarketMakerSettings(3, BigDecimal.ONE, BigDecimal.TWO, new BigDecimal("0.01"));

    private FullBotOrderSpec current(long id, Side side, BigDecimal price) {
        return new FullBotOrderSpec(id, new BotOrderSpec(side, price, BigDecimal.ONE));
    }

    private List<BotOrderSpec> targetAt(BigDecimal price) {
        return strategy.buildLadder(price, settings);
    }

    @Test
    void nothingChangesWhenCurrentMatchesTarget() {
        List<BotOrderSpec> target = targetAt(new BigDecimal("6400"));
        List<FullBotOrderSpec> currentOrders = new ArrayList<>();
        long id = 0;
        for (BotOrderSpec o : target) {
            currentOrders.add(current(id, o.side(), o.price()));
            id++;
        }

        ReconsileResult result = reconciler.reconcile(target, currentOrders);
        assertThat(result.toCancel()).isEmpty();
        assertThat(result.toPlace()).isEmpty();
    }

    @Test
    void emptyCurrentPlacesEverything() {
        List<BotOrderSpec> target = targetAt(new BigDecimal("6400"));
        List<FullBotOrderSpec> currentOrders = new ArrayList<>();

        ReconsileResult result = reconciler.reconcile(target, currentOrders);
        assertThat(result.toCancel()).isEmpty();
        assertThat(result.toPlace()).isEqualTo(target);
    }

    @Test
    void emptyTargetCancelsEverything() {
        List<BotOrderSpec> target = targetAt(new BigDecimal("6400"));
        List<FullBotOrderSpec> currentOrders = new ArrayList<>();
        long id = 0;
        for (BotOrderSpec o : target) {
            currentOrders.add(current(id, o.side(), o.price()));
            id++;
        }

        ReconsileResult result = reconciler.reconcile(List.of(), currentOrders);
        assertThat(result.toCancel()).isEqualTo(currentOrders);
        assertThat(result.toPlace()).isEmpty();
    }

    @Test
    void priceMoveCancelsAndPlacesOnlyDifference() {
        List<BotOrderSpec> target = targetAt(new BigDecimal("6410"));
        AtomicLong id = new AtomicLong(0);
        List<FullBotOrderSpec> currentOrders = targetAt(new BigDecimal("6400"))
                .stream().map(o -> current(id.getAndIncrement(), o.side(), o.price())).toList();

        ReconsileResult result = reconciler.reconcile(target, currentOrders);
        assertThat(result.toCancel())
                .extracting(FullBotOrderSpec::botOrderSpec)
                .extracting(BotOrderSpec::price)
                .containsExactlyInAnyOrder(new BigDecimal("6470.00"), new BigDecimal("6310.00"));

        assertThat(result.toPlace())
                .extracting(BotOrderSpec::price)
                .containsExactlyInAnyOrder(new BigDecimal("6500.00"), new BigDecimal("6340.00"));
    }

    @Test
    void differentQuantitySameLevelIsKept() {
        List<BotOrderSpec> target = targetAt(new BigDecimal("6400"));
        List<FullBotOrderSpec> currentOrders = new ArrayList<>();
        long id = 0;
        for (BotOrderSpec o : target) {
            if (id != 3) {
                currentOrders.add(current(id, o.side(), o.price()));
            } else {
                currentOrders.add(new FullBotOrderSpec(id, new BotOrderSpec(o.side(), o.price(), new  BigDecimal("0.004"))));
            }
            id++;
        }
        ReconsileResult result = reconciler.reconcile(target, currentOrders);
        assertThat(result.toCancel()).isEmpty();
        assertThat(result.toPlace()).isEmpty();
    }

    @Test
    void sameePriceDifferentSideAreDifferentLevels() {
        List<BotOrderSpec> target = new ArrayList<>();
        List<FullBotOrderSpec> currentOrders = new ArrayList<>();

        target.add(new BotOrderSpec(Side.BUY, new BigDecimal("6400.00"), new BigDecimal("1")));
        currentOrders.add(current(1, Side.SELL, new BigDecimal("6400.00")));

        ReconsileResult result = reconciler.reconcile(target, currentOrders);
        assertThat(result.toCancel())
                .extracting(FullBotOrderSpec::id)
                .containsExactlyInAnyOrder(1L);
        assertThat(result.toPlace())
                .extracting(BotOrderSpec::price, BotOrderSpec::side)
                .containsExactlyInAnyOrder(
                        tuple(new BigDecimal("6400.00"), Side.BUY)
                );
    }

    @Test
    void duplicateCurrentOrderIsCancelled() {
        List<BotOrderSpec> target = targetAt(new BigDecimal("6400"));
        List<FullBotOrderSpec> currentOrders = new ArrayList<>();
        long id = 0;
        for (int i = 0; i < target.size(); i++) {
            BotOrderSpec o = target.get(i);
            currentOrders.add(current(id, o.side(), o.price()));
            id++;
            if (id == target.size()) currentOrders.add(current(id, o.side(), o.price()));
        }
        ReconsileResult result = reconciler.reconcile(target, currentOrders);
        assertThat(result.toCancel())
                .extracting(
                        FullBotOrderSpec::id,
                        o -> o.botOrderSpec().side(),
                        o -> o.botOrderSpec().price())
                .containsExactlyInAnyOrder(
                        tuple(6L, Side.BUY, new BigDecimal("6310.00"))
                );
        assertThat(result.toPlace()).isEmpty();
    }

    @Test
    void nullInputsRejected() {
        List<BotOrderSpec> target = null;
        List<FullBotOrderSpec> currentOrders = new ArrayList<>();

        assertThatThrownBy(() -> reconciler.reconcile(target, currentOrders))
                .isInstanceOf(IllegalStateException.class);
    }
}
