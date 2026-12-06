package dev.lissandro.dataforge.analysis;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class IndicatorsTest {

    private static List<Double> range(int from, int to) {
        return IntStream.rangeClosed(from, to).mapToObj(i -> (double) i).toList();
    }

    @Test
    void smaUsesOnlyTheLastPeriod() {
        assertThat(Indicators.sma(range(1, 10), 4)).isEqualTo(8.5); // 7+8+9+10
    }

    @Test
    void smaDaysAgoShiftsTheWindow() {
        assertThat(Indicators.smaDaysAgo(range(1, 10), 4, 2)).isEqualTo(6.5); // 5+6+7+8
    }

    @Test
    void rsiIs100WhenPriceOnlyRises() {
        assertThat(Indicators.rsi(range(1, 30), 14)).isEqualTo(100);
    }

    @Test
    void rsiIs0WhenPriceOnlyFalls() {
        assertThat(Indicators.rsi(range(1, 30).reversed(), 14)).isEqualTo(0);
    }

    @Test
    void rsiIs50ForFlatSeries() {
        assertThat(Indicators.rsi(List.of(5.0, 5.0, 5.0, 5.0), 2)).isEqualTo(50);
    }

    @Test
    void rsiMatchesHandCalculation() {
        // ganhos +2, perdas -1 alternados: média de ganho 1, de perda 0,5 → RS 2 → RSI 66,67
        List<Double> prices = List.of(10.0, 12.0, 11.0, 13.0, 12.0);
        assertThat(Indicators.rsi(prices, 4)).isCloseTo(66.67, within(0.01));
    }

    @Test
    void changePercent() {
        assertThat(Indicators.changePercent(List.of(100.0, 50.0, 150.0), 2)).isCloseTo(50, within(1e-9));
    }

    @Test
    void drawdownFromHigh() {
        assertThat(Indicators.drawdownFromHighPercent(List.of(100.0, 200.0, 150.0))).isCloseTo(25, within(1e-9));
        assertThat(Indicators.drawdownFromHighPercent(List.of(100.0, 200.0))).isZero();
    }

    @Test
    void rejectsShortHistory() {
        assertThatThrownBy(() -> Indicators.sma(range(1, 3), 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("insuficiente");
    }
}
