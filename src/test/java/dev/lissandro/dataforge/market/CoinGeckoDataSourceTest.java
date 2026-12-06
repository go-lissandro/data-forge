package dev.lissandro.dataforge.market;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CoinGeckoDataSourceTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void parsesPricesKeepingLastValueOfEachDay() throws Exception {
        // 2026-01-01 00:00, 2026-01-02 00:00, 2026-01-02 15:00 (preço do momento, o último do dia)
        String json = """
                {"prices": [[1767225600000, 100.5], [1767312000000, 110.0], [1767366000000, 112.25]],
                 "market_caps": [], "total_volumes": []}
                """;
        List<PricePoint> points = CoinGeckoDataSource.parse("bitcoin", mapper.readTree(json));

        assertThat(points).containsExactly(
                new PricePoint(LocalDate.of(2026, 1, 1), 100.5),
                new PricePoint(LocalDate.of(2026, 1, 2), 112.25));
    }

    @Test
    void failsClearlyWithoutPrices() throws Exception {
        assertThatThrownBy(() -> CoinGeckoDataSource.parse("x", mapper.readTree("{\"error\":\"coin not found\"}")))
                .isInstanceOf(MarketDataException.class)
                .hasMessageContaining("x");
    }
}
