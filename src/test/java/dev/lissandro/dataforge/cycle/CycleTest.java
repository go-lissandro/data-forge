package dev.lissandro.dataforge.cycle;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class CycleTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void parsesFearGreedOldestFirst() throws Exception {
        String json = """
                {"name":"Fear and Greed Index","data":[
                  {"value":"8","value_classification":"Extreme Fear","timestamp":"1796515200"},
                  {"value":"9","value_classification":"Extreme Fear","timestamp":"1796428800"}]}
                """;
        assertThat(CycleClient.parseFearGreed(mapper.readTree(json))).containsExactly(
                new FearGreedPoint(LocalDate.of(2026, 12, 5), 9, "Extreme Fear"),
                new FearGreedPoint(LocalDate.of(2026, 12, 6), 8, "Extreme Fear"));
    }

    @Test
    void parsesBtcDominance() throws Exception {
        String json = "{\"data\":{\"market_cap_percentage\":{\"btc\":54.69,\"eth\":11.2}}}";
        assertThat(CycleClient.parseDominance(mapper.readTree(json))).isEqualTo(54.69);
    }

    @Test
    void snapshotComputesAveragesAndDominanceChange() {
        LocalDate today = LocalDate.of(2026, 12, 6);
        List<CycleRecord> records = new ArrayList<>();
        for (int i = 35; i >= 0; i--) {
            CycleRecord r = new CycleRecord(today.minusDays(i));
            r.setFearGreed(i == 0 ? 80 : 50, i == 0 ? "Extreme Greed" : "Neutral");
            r.setBtcDominance(60 - (35 - i) * 0.1); // cai 0,1 ponto por dia
            records.add(r);
        }
        CycleSnapshot s = CycleService.snapshot(records, today);

        assertThat(s.fearGreed()).isEqualTo(80);
        assertThat(s.fearGreedLabel()).isEqualTo("Ganância extrema");
        assertThat(s.fearGreedAvg30d()).isCloseTo(51, within(0.01)); // 29 dias de 50 + 1 de 80
        assertThat(s.btcDominanceChange30d()).isCloseTo(-3.0, within(1e-9));
        assertThat(s.readings()).anyMatch(r -> r.startsWith("Ganância extrema"))
                .anyMatch(r -> r.contains("dinheiro indo para altcoins"));
    }

    @Test
    void snapshotWithoutDataIsNull() {
        assertThat(CycleService.snapshot(List.of(), LocalDate.now())).isNull();
    }

    @Test
    void readingsForExtremeFear() {
        assertThat(CycleService.readings(8, 15.0, 54.7, null))
                .containsExactly(
                        "Medo extremo (15 ou menos): zona de extremo. No histórico desde 2018, o que veio depois variou muito; veja o backtest",
                        "Dominância do BTC em 54,7%");
        assertThat(CycleService.readings(20, 20.0, null, null)).containsExactly("Medo extremo: o mercado está muito pessimista");
    }

    @Test
    void snapshotFlagsExtremeFear() {
        LocalDate today = LocalDate.of(2026, 12, 6);
        CycleRecord r = new CycleRecord(today);
        r.setFearGreed(15, "Extreme Fear");
        assertThat(CycleService.snapshot(List.of(r), today).extremeFear()).isTrue();
        r.setFearGreed(16, "Extreme Fear");
        assertThat(CycleService.snapshot(List.of(r), today).extremeFear()).isFalse();
    }
}
