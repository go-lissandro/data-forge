package dev.lissandro.dataforge.alert;

import dev.lissandro.dataforge.service.CoinReport;
import dev.lissandro.dataforge.service.MarketOverview;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dev.lissandro.dataforge.alert.AlertEvent.Type.*;
import static dev.lissandro.dataforge.alert.Fixtures.coin;
import static dev.lissandro.dataforge.alert.Fixtures.market;
import static dev.lissandro.dataforge.analysis.MarketPhase.*;
import static org.assertj.core.api.Assertions.assertThat;

class AlertDetectorTest {

    /** Estado persistido entre as rodadas, como no banco. */
    private final Map<String, AlertState> db = new HashMap<>();

    private List<AlertEvent> run(List<CoinReport> coins, MarketOverview overview) {
        AlertDetector.Result r = new AlertDetector(new HashMap<>(db), Instant.now()).detect(coins, overview);
        r.changedStates().forEach(s -> db.put(s.getKey(), s));
        return r.events();
    }

    private List<AlertEvent> run(CoinReport coin) {
        return run(List.of(coin), market(20, BEAR, 40));
    }

    @Test
    void firstRunOnlyRecordsState() {
        assertThat(run(List.of(coin("bitcoin", 10, BEAR, 20, false)), market(10, BEAR, 8))).isEmpty();
        assertThat(db).containsKeys("phase:bitcoin", "cross:bitcoin", "rsi:bitcoin", "phase:_market", "fng");
        // já estava em extremo no primeiro contato: não avisa de novo na rodada seguinte
        assertThat(run(List.of(coin("bitcoin", 10, BEAR, 20, false)), market(10, BEAR, 8))).isEmpty();
    }

    @Test
    void phaseChangeNeedsTwoConsecutiveRefreshes() {
        run(coin("solana", 22, BEAR, 40, false));
        assertThat(run(coin("solana", 34, ACUMULACAO, 48, false))).isEmpty();
        List<AlertEvent> events = run(coin("solana", 35, ACUMULACAO, 48, false));
        assertThat(events).singleElement().satisfies(e -> {
            assertThat(e.type()).isEqualTo(PHASE_CHANGE);
            assertThat(e.text()).contains("Solana", "Bear market → Acumulação", "score 35");
        });
        assertThat(run(coin("solana", 36, ACUMULACAO, 48, false))).isEmpty();
    }

    @Test
    void flickeringPhaseDoesNotAlert() {
        run(coin("solana", 29, BEAR, 40, false));
        for (int i = 0; i < 5; i++) {
            assertThat(run(coin("solana", 31, ACUMULACAO, 40, false))).isEmpty();
            assertThat(run(coin("solana", 29, BEAR, 40, false))).isEmpty();
        }
    }

    @Test
    void extremeOversoldRearmsOnlyAboveThirty() {
        run(coin("bitcoin", 10, BEAR, 35, false));
        assertThat(run(coin("bitcoin", 8, BEAR, 24, false))).extracting(AlertEvent::type).containsExactly(EXTREME_OVERSOLD);
        assertThat(run(coin("bitcoin", 8, BEAR, 27, false))).isEmpty();   // saiu, mas sem folga
        assertThat(run(coin("bitcoin", 8, BEAR, 23, false))).isEmpty();   // voltou: não repete
        assertThat(run(coin("bitcoin", 8, BEAR, 31, false))).isEmpty();   // rearmou
        assertThat(run(coin("bitcoin", 8, BEAR, 22, false))).extracting(AlertEvent::type).containsExactly(EXTREME_OVERSOLD);
    }

    @Test
    void fearAndGreedRearmsAboveTwentyFive() {
        CoinReport btc = coin("bitcoin", 10, BEAR, 40, false);
        run(List.of(btc), market(10, BEAR, 30));
        assertThat(run(List.of(btc), market(10, BEAR, 15))).extracting(AlertEvent::type).containsExactly(EXTREME_FEAR);
        assertThat(run(List.of(btc), market(10, BEAR, 22))).isEmpty();
        assertThat(run(List.of(btc), market(10, BEAR, 12))).isEmpty();
        assertThat(run(List.of(btc), market(10, BEAR, 26))).isEmpty();
        assertThat(run(List.of(btc), market(10, BEAR, 9))).singleElement()
                .satisfies(e -> assertThat(e.text()).contains("Fear &amp; Greed em 9"));
    }

    @Test
    void crossesAreConfirmedLikePhases() {
        run(coin("ethereum", 40, ACUMULACAO, 50, false));
        assertThat(run(coin("ethereum", 40, ACUMULACAO, 50, true))).isEmpty();
        assertThat(run(coin("ethereum", 40, ACUMULACAO, 50, true))).extracting(AlertEvent::type).containsExactly(GOLDEN_CROSS);
        run(coin("ethereum", 40, ACUMULACAO, 50, false));
        assertThat(run(coin("ethereum", 40, ACUMULACAO, 50, false))).extracting(AlertEvent::type).containsExactly(DEATH_CROSS);
    }

    @Test
    void marketPhaseChange() {
        CoinReport btc = coin("bitcoin", 10, BEAR, 40, false);
        run(List.of(btc), market(25, BEAR, 40));
        run(List.of(btc), market(32, ACUMULACAO, 40));
        assertThat(run(List.of(btc), market(33, ACUMULACAO, 40))).singleElement().satisfies(e -> {
            assertThat(e.type()).isEqualTo(MARKET_PHASE_CHANGE);
            assertThat(e.text()).contains("Mercado", "Bear market → Acumulação", "score médio 33");
        });
    }

    @Test
    void namesAreReadable() {
        assertThat(MessageFormat.coinName("avalanche-2")).isEqualTo("Avalanche");
        assertThat(MessageFormat.coinName("bitcoin")).isEqualTo("Bitcoin");
    }
}
