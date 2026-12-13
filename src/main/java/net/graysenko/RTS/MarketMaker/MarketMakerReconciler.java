package net.graysenko.RTS.MarketMaker;

import net.graysenko.RTS.MarketMaker.Records.BotRelated.Order.BotOrderSpec;
import net.graysenko.RTS.MarketMaker.Records.BotRelated.Order.FullBotOrderSpec;
import net.graysenko.RTS.MarketMaker.Records.LevelKey;
import net.graysenko.RTS.MarketMaker.Records.ReconsileResult;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class MarketMakerReconciler {

    public ReconsileResult reconcile(List<BotOrderSpec> targetOrders, List<FullBotOrderSpec> currentOrders){
        if (targetOrders == null || currentOrders == null)
            throw new IllegalStateException("BotOrders or FullBotOrders list is null!");

        Set<LevelKey> targetKeys = targetOrders.stream().map(LevelKey::of).collect(Collectors.toSet());
        Set<LevelKey> toKeep = new HashSet<>();

        List<FullBotOrderSpec> toCancel = new ArrayList<>();
        List<BotOrderSpec> toPlace = new ArrayList<>();

        for (FullBotOrderSpec order : currentOrders) {
            LevelKey currentKey = LevelKey.of(order.botOrderSpec());

            if (targetKeys.contains(currentKey)) {
                boolean keepStatus = toKeep.add(currentKey);
                if (!keepStatus) {
                    toCancel.add(order);
                }
            } else {
                toCancel.add(order);
            }
        }

        for(BotOrderSpec spec : targetOrders) {
            LevelKey key = LevelKey.of(spec);

            if (!toKeep.contains(key)) {
                toPlace.add(spec);
            }
        }
        return new ReconsileResult(toCancel, toPlace);
    }
}
