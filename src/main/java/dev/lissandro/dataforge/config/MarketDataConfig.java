package dev.lissandro.dataforge.config;

import dev.lissandro.dataforge.market.BinanceDataSource;
import dev.lissandro.dataforge.market.CoinGeckoDataSource;
import dev.lissandro.dataforge.market.DemoDataSource;
import dev.lissandro.dataforge.market.MarketDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.time.Clock;

@Configuration
public class MarketDataConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    MarketDataSource marketDataSource(DataForgeProperties properties, RestClient.Builder builder, Clock clock) {
        return switch (properties.source().toLowerCase()) {
            case "binance" -> new BinanceDataSource(builder, properties.binance().baseUrl(), clock);
            case "coingecko" -> new CoinGeckoDataSource(builder, properties);
            case "demo" -> new DemoDataSource(clock);
            default -> throw new IllegalStateException(
                    "dataforge.source inválido: '" + properties.source() + "' (use binance, coingecko ou demo)");
        };
    }
}
