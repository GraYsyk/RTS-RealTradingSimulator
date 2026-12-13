package net.graysenko.RTS.MarketMaker;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.graysenko.RTS.MarketMaker.Records.BotRelated.BotAssetPair;
import net.graysenko.RTS.MarketMaker.Records.BotRelated.Order.BotOrderSpec;
import net.graysenko.RTS.MarketMaker.Records.BotRelated.Order.FullBotOrderSpec;
import net.graysenko.RTS.MarketMaker.Records.Config.BotProperties;
import net.graysenko.RTS.MarketMaker.Records.ReconsileResult;
import net.graysenko.RTS.MarketMaker.Services.BotAccountService;
import net.graysenko.RTS.MatchingEngine.Enums.OrderType;
import net.graysenko.RTS.MatchingEngine.Enums.Side;
import net.graysenko.RTS.MatchingEngine.Enums.Status;
import net.graysenko.RTS.Persistent.Entities.Asset;
import net.graysenko.RTS.Persistent.Entities.OrderEntity;
import net.graysenko.RTS.Persistent.Entities.User;
import net.graysenko.RTS.Persistent.Repositories.OrderRepository;
import net.graysenko.RTS.Persistent.Services.AssetService;
import net.graysenko.RTS.Persistent.Services.OrderService;
import net.graysenko.RTS.Persistent.Services.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor(onConstructor = @__(@Autowired))
@ConditionalOnProperty(prefix = "rts.bot", name = "enabled", havingValue = "true")
public class MarketMakerBot {

    private final BotProperties botProperties;
    private final PriceProvider priceProvider; //example, BinancePriceProvider
    private final MarketMakerStrategy strategy;
    private final MarketMakerReconciler reconciler;
    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final UserService userService;
    private final AssetService assetService;

    @Scheduled(fixedDelayString = "${rts.bot.interval}")
    public void refresh() {
        for (String symbol : botProperties.symbols()) {
            try {
                tickSymbol(symbol);
            } catch (Exception e) {
                log.error("BotScheduler: tick for {} failed", symbol, e);
            }
        }
    }

    public void tickSymbol(String symbol) {
        Asset asset = assetService.findApprovedAsset(symbol);
        if (asset == null) {
            log.warn("Unable to find approved asset for {}", symbol);
            return;
        }
        User buyBot = userService.findByEmail(BotAccountService.buyBotEmail(symbol));
        User sellBot = userService.findByEmail(BotAccountService.sellBotEmail(symbol));
        if (buyBot == null) {
            log.warn("BotScheduler: Buy BOT for asset {} was not found! Skipping...", symbol);
            return;
        }
        if (sellBot == null) {
            log.warn("BotScheduler: Sell BOT for asset {} was not found! Skipping...", symbol);
            return;
        }
        BigDecimal price = priceProvider.getPriceForAsset(symbol).orElse(null);
        if (price == null) {
            log.warn("BotScheduler: Price for asset {} was not found! Check your price provider connection! Skipping...", symbol);
            return;
        }
        List<BotOrderSpec> targetOrders = strategy.buildLadder(price, botProperties.toSettings());
        List<FullBotOrderSpec> currentOrders = loadCurrentBotOrders(new BotAssetPair(buyBot, sellBot, asset, price));
        ReconsileResult reconsileResult = reconciler.reconcile(targetOrders, currentOrders);
        int cancelled = cancelAll(reconsileResult.toCancel(), symbol);
        int placed = placeAll(reconsileResult.toPlace(), buyBot, sellBot, asset);

        log.info("{} {}: cancel {}, place {}, keep {}",
                symbol,
                price,
                cancelled,
                placed,
                currentOrders.size() - reconsileResult.toCancel().size()
                );
    }

    private List<FullBotOrderSpec> loadCurrentBotOrders(BotAssetPair targetBotPair) {
        List<OrderEntity> botOrders =
                orderRepository.findByUserInAndAsset_IdAndStatusIn(
                        List.of(targetBotPair.buyBot(), targetBotPair.sellBot()),
                        targetBotPair.asset().getId(),
                        List.of(Status.OPEN, Status.PARTIALLY_FILLED));
        List<FullBotOrderSpec> orderSpecs = new ArrayList<>();
        for (OrderEntity order : botOrders) {
            BotOrderSpec botOrderSpec = new BotOrderSpec(
                    order.getSide(),
                    order.getPrice(),
                    order.getRemainingQuantity());
            orderSpecs.add(new FullBotOrderSpec(order.getId(), botOrderSpec));
        }
        return orderSpecs;
    }

    private int cancelAll(List<FullBotOrderSpec> toCancel, String symbol) {
        int cancelAmount = 0;
        for (FullBotOrderSpec order : toCancel) {
            try {
                Status cancelStatus = orderService.cancelOrder(order.id());
                log.debug("{} cancel order ID: {} ({} {}) with STATUS: {}",
                        symbol,
                        order.id(),
                        order.botOrderSpec().side(),
                        order.botOrderSpec().price(),
                        cancelStatus);
                cancelAmount++;
            } catch (Exception e) {
                log.error("BotScheduler: Error occurred while canceling the order with ID: {}! Error msg: ", order.id(), e);
            }
        }
        return cancelAmount;
    }

    private int placeAll(List<BotOrderSpec> toPlace,
                         User buyBot,
                         User sellBot,
                         Asset asset) {
        int placedAmount = 0;
        for (BotOrderSpec order : toPlace) {
            try {
                if (order.side() == Side.BUY) {
                    orderService.placeOrder(
                            buyBot,
                            asset,
                            Side.BUY,
                            OrderType.LIMIT,
                            order.price(),
                            order.quantity());
                } else if (order.side() == Side.SELL) {
                    orderService.placeOrder(
                            sellBot,
                            asset,
                            Side.SELL,
                            OrderType.LIMIT,
                            order.price(),
                            order.quantity());
                }
                placedAmount++;
            } catch (Exception e) {
                log.error("BotScheduler: {} Error occurred while placing the order with price {}! Error msg: ",
                        asset.getSymbol(),
                        order.price(), e);
            }
        }
        return placedAmount;
    }
}
