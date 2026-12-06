package dev.lissandro.dataforge.backtest;

import dev.lissandro.dataforge.analysis.BullScoreCalculator;
import dev.lissandro.dataforge.analysis.MarketPhase;
import dev.lissandro.dataforge.analysis.ScorePoint;
import dev.lissandro.dataforge.cycle.FearGreedPoint;
import dev.lissandro.dataforge.market.PricePoint;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class BacktestServiceTest {

    private static final LocalDate START = LocalDate.of(2022, 1, 1);

    /** Série diária: preço sobe 1 por dia; fases alternam BULL/BEAR; RSI baixo a cada 100 dias. */
    private static List<ScorePoint> series(int n) {
        List<ScorePoint> s = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            MarketPhase phase = i % 2 == 0 ? MarketPhase.BULL : MarketPhase.BEAR;
            double rsi = i % 100 < 3 ? 20 : 50; // 3 dias seguidos de RSI 20 a cada 100 dias
            s.add(new ScorePoint(START.plusDays(i), 100 + i, phase == MarketPhase.BULL ? 80 : 10, phase, rsi, 0, 0));
        }
        return s;
    }

    private static List<BacktestService.Day> days(List<ScorePoint> s) {
        return s.stream().map(p -> new BacktestService.Day(p, null)).toList();
    }

    @Test
    void forwardReturnNeedsEnoughFuture() {
        List<BacktestService.Day> d = days(series(3));
        assertThat(BacktestService.forward(d, 0, 2)).hasValueSatisfying(v -> assertThat(v).isCloseTo(2, within(1e-9)));
        assertThat(BacktestService.forward(d, 1, 2)).isEmpty();
    }

    @Test
    void medianIsRobustToOutliers() {
        assertThat(BacktestService.median(List.of(1.0, 2.0, 1000.0))).isEqualTo(2.0);
        assertThat(BacktestService.median(List.of(1.0, 3.0))).isEqualTo(2.0);
        assertThat(BacktestService.median(List.of())).isNull();
    }

    @Test
    void phaseStatsCountOnlyDaysInThePhase() {
        List<BacktestService.Day> d = days(series(400));
        BacktestResult.PhaseStats bull = BacktestService.stats(d, MarketPhase.BULL,
                x -> x.point().phase() == MarketPhase.BULL, x -> true);
        assertThat(bull.days()).isEqualTo(200);
        assertThat(bull.share()).isEqualTo(0.5);
        assertThat(bull.positive90d()).isEqualTo(1.0);
        assertThat(bull.median180d()).isNotNull();
    }

    @Test
    void episodesGroupNearbyDays() {
        // 400 dias com RSI 20 nos dias 0-2, 100-102, 200-202, 300-302 → 12 dias em 4 episódios
        BacktestService.SignalStats1 st = BacktestService.measure(days(series(400)),
                x -> x.point().rsi14() < 25, x -> true);
        assertThat(st.days()).isEqualTo(12);
        assertThat(st.episodes()).isEqualTo(4);
        assertThat(st.excess90()).isNotNull();
    }

    @Test
    void analyzeSplitsPeriodsAndMeasuresExtremes() {
        List<ScorePoint> s = series(800); // 2022-01-01 até 2024-03
        List<FearGreedPoint> fg = s.stream()
                .map(p -> new FearGreedPoint(p.date(), p.date().getDayOfMonth() == 1 ? 10 : 50, "x"))
                .toList();
        BacktestResult r = BacktestService.analyze("teste", "demo", s, fg);

        assertThat(r.periods()).extracting(BacktestResult.Period::label).containsExactly("2022–2022", "2023 em diante");
        assertThat(r.periods().get(0).baseline().days()).isEqualTo(365);
        assertThat(r.extremes()).extracting(BacktestResult.SignalStats::code).containsExactly("RSI_LT_25", "FNG_LE_15");
        BacktestResult.SignalStats fear = r.extremes().get(1);
        assertThat(fear.days()).isEqualTo(27);     // um dia por mês
        // dia 1º de cada mês: depois de meses de 31 dias o intervalo passa de 30 e abre um episódio novo;
        // depois de meses de 28/30 dias, junta com o anterior → 16 episódios
        assertThat(fear.episodes()).isEqualTo(16);
        assertThat(fear.byPeriod()).hasSize(2);
    }

    @Test
    void scoreSeriesNeverLooksAhead() {
        // o score de um dia não pode mudar quando dias futuros são adicionados
        BullScoreCalculator calc = new BullScoreCalculator();
        List<PricePoint> prices = new ArrayList<>();
        LocalDate start = LocalDate.of(2020, 1, 1);
        for (int i = 0; i < 500; i++) prices.add(new PricePoint(start.plusDays(i), 100 + 30 * Math.sin(i / 20.0) + i * 0.1));

        List<ScorePoint> shortRun = calc.scoreSeries("x", prices.subList(0, 400), 400);
        List<ScorePoint> longRun = calc.scoreSeries("x", prices, 500);

        assertThat(longRun.subList(0, shortRun.size())).isEqualTo(shortRun);
        assertThat(shortRun.getFirst().date()).isEqualTo(start.plusDays(199));
    }
}
