package dev.lissandro.dataforge.market;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BinanceDataSourceTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void parsesClosePriceOfEachCandle() throws Exception {
        // formato real do endpoint klines (abertura em 2026-12-05 e 2026-12-06, UTC)
        String json = """
                [[1796428800000,"45500.0","45937.5","40832.87","43078.71","130651.8",1796515199999,"5697921978.4",11739772,"64361.5","2806503853.9","0"],
                 [1796515200000,"43077.93","47314.31","42938.99","46721.03","35057.5",1796601599999,"1583218485.1",4268792,"17647.4","796329909.2","0"]]
                """;
        assertThat(BinanceDataSource.parse(mapper.readTree(json))).containsExactly(
                new PricePoint(LocalDate.of(2026, 12, 5), 43078.71),
                new PricePoint(LocalDate.of(2026, 12, 6), 46721.03));
    }

    @Test
    void failsClearlyOnErrorResponse() throws Exception {
        assertThatThrownBy(() -> BinanceDataSource.parse(mapper.readTree("{\"code\":-1121,\"msg\":\"Invalid symbol.\"}")))
                .isInstanceOf(MarketDataException.class)
                .hasMessageContaining("Invalid symbol");
    }
}
