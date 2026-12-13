package net.graysenko.RTS.MarketMaker.Records.Config;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

@Validated
@ConfigurationProperties(prefix = "rts.bot")
public record BotProperties(
        boolean enabled,

        @NotNull @DurationMin(seconds = 1)
        Duration interval,
        @NotNull @DurationMin(minutes = 1)
        Duration refillInterval,
        @NotEmpty
        List<String> symbols,

        @Positive
        int levels,
        @Positive @NotNull
        BigDecimal gridStepPercent,
        @Positive @NotNull
        BigDecimal zonePercent,
        @Positive @NotNull
        BigDecimal quantity,
        @Positive @NotNull
        BigDecimal pointsBalance
) {
        public MarketMakerSettings toSettings() {return new MarketMakerSettings(levels, gridStepPercent, zonePercent, quantity);}
}
