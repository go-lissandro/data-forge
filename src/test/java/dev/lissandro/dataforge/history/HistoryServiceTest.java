package dev.lissandro.dataforge.history;

import dev.lissandro.dataforge.analysis.BullScoreCalculator;
import dev.lissandro.dataforge.analysis.CoinAnalysis;
import dev.lissandro.dataforge.analysis.MarketPhase;
import dev.lissandro.dataforge.analysis.ScorePoint;
import dev.lissandro.dataforge.market.PricePoint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class HistoryServiceTest {

    @Autowired HistoryService history;
    @Autowired ScoreRecordRepository repository;
    @Autowired BullScoreCalculator calculator;

    private final LocalDate today = LocalDate.of(2026, 12, 6);

    @BeforeEach
    void clean() {
        repository.deleteAll();
    }

    private List<PricePoint> uptrend(int days) {
        List<PricePoint> points = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            points.add(new PricePoint(today.minusDays(days - 1 - i), 100 * Math.pow(1.003, i) * (1 + 0.03 * Math.sin(i / 3.0))));
        }
        return points;
    }

    @Test
    void firstRecordBackfillsAndSecondOnlyUpdatesToday() {
        List<PricePoint> prices = uptrend(400);
        CoinAnalysis a = calculator.analyze("teste", prices);

        history.record(a, prices);
        assertThat(repository.countByCoinId("teste")).isEqualTo(61); // backfill-days=60 no perfil test, mais hoje

        history.record(a, prices);
        assertThat(repository.countByCoinId("teste")).isEqualTo(61);
        assertThat(repository.findByCoinIdAndDate("teste", today)).get()
                .extracting(ScoreRecord::getScore).isEqualTo(a.score());
    }

    @Test
    void recordsFromAnOldFormulaAreRecomputed() {
        // registro "antigo": versão nula, como os gravados antes do campo existir
        ScoreRecord old = new ScoreRecord("teste", new ScorePoint(today.minusDays(500), 1, 0, MarketPhase.BEAR, 0, 0, 0));
        org.springframework.test.util.ReflectionTestUtils.setField(old, "formulaVersion", null);
        repository.save(old);

        List<PricePoint> prices = uptrend(400);
        history.record(calculator.analyze("teste", prices), prices);

        assertThat(repository.findByCoinIdAndDate("teste", today.minusDays(500))).isEmpty();
        assertThat(repository.countByCoinIdAndFormulaVersion("teste", BullScoreCalculator.FORMULA_VERSION)).isEqualTo(61);
    }

    @Test
    void marketAverageGroupsByDay() {
        ScorePoint p1 = new ScorePoint(today, 1, 20, MarketPhase.BEAR, 40, -10, 30);
        ScorePoint p2 = new ScorePoint(today, 1, 60, MarketPhase.BULL_INICIAL, 55, 10, 5);
        repository.save(new ScoreRecord("a", p1));
        repository.save(new ScoreRecord("b", p2));

        assertThat(history.marketHistory(today.minusDays(1)))
                .containsExactly(new MarketScoreDay(today, 40.0, 2));
    }

    @Test
    void phaseStatusFindsWhenCurrentPhaseStarted() {
        List<ScoreRecord> records = new ArrayList<>();
        MarketPhase[] phases = {MarketPhase.BULL, MarketPhase.ACUMULACAO, MarketPhase.BEAR, MarketPhase.BEAR, MarketPhase.BEAR};
        for (int i = 0; i < phases.length; i++) {
            records.add(new ScoreRecord("x", new ScorePoint(today.minusDays(phases.length - 1 - i), 1, 0, phases[i], 0, 0, 0)));
        }
        PhaseStatus status = HistoryService.phaseStatusOf(records);

        assertThat(status.since()).isEqualTo(today.minusDays(2));
        assertThat(status.previousPhase()).isEqualTo(MarketPhase.ACUMULACAO);
        assertThat(HistoryService.phaseStatusOf(List.of())).isNull();
    }
}
