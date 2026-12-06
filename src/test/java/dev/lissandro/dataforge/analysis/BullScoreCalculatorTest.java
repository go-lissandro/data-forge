package dev.lissandro.dataforge.analysis;

import dev.lissandro.dataforge.market.PricePoint;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntToDoubleFunction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BullScoreCalculatorTest {

    private final BullScoreCalculator calculator = new BullScoreCalculator();

    private static List<PricePoint> series(int days, IntToDoubleFunction priceOfDay) {
        LocalDate start = LocalDate.of(2026, 1, 1);
        List<PricePoint> points = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            points.add(new PricePoint(start.plusDays(i), priceOfDay.applyAsDouble(i)));
        }
        return points;
    }

    /** Alta firme, com recuos pequenos (RSI saudável, não 100). */
    private static double steadyUptrend(int day) {
        return 100 * Math.pow(1.004, day) * (1 + 0.03 * Math.sin(day / 3.0));
    }

    @Test
    void steadyUptrendIsBull() {
        CoinAnalysis a = calculator.analyze("up", series(365, BullScoreCalculatorTest::steadyUptrend));

        assertThat(a.goldenCross()).isTrue();
        assertThat(a.price()).isGreaterThan(a.sma200());
        assertThat(a.components().trend()).isEqualTo(35);
        assertThat(a.score()).isGreaterThanOrEqualTo(70);
        assertThat(a.phase()).isEqualTo(MarketPhase.BULL);
    }

    @Test
    void steadyDowntrendIsBear() {
        CoinAnalysis a = calculator.analyze("down",
                series(365, d -> 1000 * Math.pow(0.995, d) * (1 + 0.03 * Math.sin(d / 3.0))));

        assertThat(a.goldenCross()).isFalse();
        assertThat(a.components().trend()).isZero();
        assertThat(a.score()).isLessThan(30);
        assertThat(a.phase()).isEqualTo(MarketPhase.BEAR);
        assertThat(a.signals()).anyMatch(s -> s.contains("abaixo da média de 200"));
    }

    @Test
    void parabolicRunIsEuphoria() {
        // lateral por 300 dias e depois explosão de alta
        CoinAnalysis a = calculator.analyze("moon",
                series(365, d -> d < 300 ? 100 : 100 * Math.pow(1.03, d - 300)));

        assertThat(a.rsi14()).isGreaterThan(80);
        assertThat(a.distanceFromSma200()).isGreaterThan(60);
        assertThat(a.phase()).isEqualTo(MarketPhase.EUFORIA);
    }

    @Test
    void detectsRecentGoldenCross() {
        // caiu por 300 dias, depois virou forte: a média de 50 cruza a de 200 por volta do dia 347
        CoinAnalysis a = calculator.analyze("turn",
                series(365, d -> d < 300 ? 200 - d * 0.4 : 80 + (d - 300) * 1.5));

        assertThat(a.goldenCross()).isTrue();
        assertThat(a.signals()).anyMatch(s -> s.startsWith("Cruz dourada recente"));
    }

    @Test
    void scoreStaysWithinBounds() {
        CoinAnalysis a = calculator.analyze("up", series(365, BullScoreCalculatorTest::steadyUptrend));
        assertThat(a.score()).isBetween(0, 100);
        assertThat(a.history()).hasSize(180);
    }

    @Test
    void rejectsShortHistory() {
        assertThatThrownBy(() -> calculator.analyze("new", series(100, d -> 1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("200");
    }

    @Test
    void phaseThresholds() {
        assertThat(BullScoreCalculator.phase(29, 50, 0)).isEqualTo(MarketPhase.BEAR);
        assertThat(BullScoreCalculator.phase(30, 50, 0)).isEqualTo(MarketPhase.ACUMULACAO);
        assertThat(BullScoreCalculator.phase(50, 50, 0)).isEqualTo(MarketPhase.BULL_INICIAL);
        assertThat(BullScoreCalculator.phase(70, 50, 0)).isEqualTo(MarketPhase.BULL);
        assertThat(BullScoreCalculator.phase(90, 85, 70)).isEqualTo(MarketPhase.EUFORIA);
    }
}
