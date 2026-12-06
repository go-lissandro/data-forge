package dev.lissandro.dataforge.backtest;

import dev.lissandro.dataforge.analysis.BullScoreCalculator;
import dev.lissandro.dataforge.analysis.MarketPhase;
import dev.lissandro.dataforge.analysis.ScorePoint;
import dev.lissandro.dataforge.market.PricePoint;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class BacktestServiceTest {

    private static List<ScorePoint> series(double... prices) {
        List<ScorePoint> s = new ArrayList<>();
        LocalDate start = LocalDate.of(2020, 1, 1);
        for (int i = 0; i < prices.length; i++) {
            MarketPhase phase = i % 2 == 0 ? MarketPhase.BULL : MarketPhase.BEAR;
            s.add(new ScorePoint(start.plusDays(i), prices[i], 0, phase, 0, 0, 0));
        }
        return s;
    }

    @Test
    void forwardReturnNeedsEnoughFuture() {
        List<ScorePoint> s = series(100, 110, 120);
        assertThat(BacktestService.forward(s, 0, 2)).get().asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.DOUBLE)
                .isCloseTo(20, within(1e-9));
        assertThat(BacktestService.forward(s, 1, 2)).isEmpty();
    }

    @Test
    void statsCountOnlyDaysInThePhase() {
        // 200 dias: preço sobe 1 por dia; fases alternam BULL/BEAR
        double[] prices = new double[200];
        for (int i = 0; i < prices.length; i++) prices[i] = 100 + i;
        List<ScorePoint> s = series(prices);

        BacktestResult.PhaseStats bull = BacktestService.stats(s, MarketPhase.BULL, p -> p.phase() == MarketPhase.BULL);
        assertThat(bull.days()).isEqualTo(100);
        assertThat(bull.share()).isEqualTo(0.5);
        assertThat(bull.positive90d()).isEqualTo(1.0);
        // dia 0 (preço 100) até o dia 30 (preço 130) = +30%
        assertThat(bull.avgReturn30d()).isPositive();
        assertThat(bull.avgReturn180d()).isNotNull();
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
