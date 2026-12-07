package net.graysenko.RTS.PersistentTests;

import net.graysenko.RTS.MarketMakerTests.Util.FakePriceProvider;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.postgresql.PostgreSQLContainer;

@TestConfiguration(proxyBeanMethods = false)
public class PostgreTestConfig {

    @Bean
    @ServiceConnection
    public PostgreSQLContainer postgreSQLContainer() {
        return new PostgreSQLContainer("postgres:16-alpine");
    }

    @Bean
    @Primary
    public FakePriceProvider fakePriceProvider() {
        return new FakePriceProvider();
    }
}
