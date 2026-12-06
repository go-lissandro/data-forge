package dev.lissandro.dataforge.history;

import dev.lissandro.dataforge.analysis.BullScoreCalculator;
import dev.lissandro.dataforge.analysis.CoinAnalysis;
import dev.lissandro.dataforge.analysis.MarketPhase;
import dev.lissandro.dataforge.analysis.ScorePoint;
import dev.lissandro.dataforge.config.DataForgeProperties;
import dev.lissandro.dataforge.market.PricePoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Guarda um score por moeda por dia e responde perguntas sobre a evolução. */
@Service
public class HistoryService {

    private static final Logger log = LoggerFactory.getLogger(HistoryService.class);

    private final ScoreRecordRepository repository;
    private final BullScoreCalculator calculator;
    private final DataForgeProperties properties;

    public HistoryService(ScoreRecordRepository repository, BullScoreCalculator calculator,
                          DataForgeProperties properties) {
        this.repository = repository;
        this.calculator = calculator;
        this.properties = properties;
    }

    /**
     * Grava o score de hoje. Na primeira vez que vê a moeda, ou quando a fórmula do score mudou de
     * versão, também calcula e grava os scores dos dias anteriores (backfill). Registros de versões
     * antigas são apagados antes, para o histórico não misturar fórmulas.
     */
    @Transactional
    public void record(CoinAnalysis analysis, List<PricePoint> priceHistory) {
        String coin = analysis.coinId();
        int version = BullScoreCalculator.FORMULA_VERSION;
        if (properties.backfillDays() > 0
                && repository.countByCoinIdAndFormulaVersion(coin, version) < properties.backfillDays() / 2) {
            int removed = repository.deleteOutdated(coin, version);
            List<ScorePoint> past = calculator.scoreSeries(coin, priceHistory, properties.backfillDays());
            upsertAll(coin, past);
            log.info("Histórico de {} preenchido com {} dias (fórmula v{}; {} registros antigos removidos)",
                    coin, past.size(), version, removed);
        }
        upsertAll(coin, List.of(ScorePoint.of(analysis)));
    }

    private void upsertAll(String coin, List<ScorePoint> points) {
        if (points.isEmpty()) return;
        Map<LocalDate, ScoreRecord> existing = repository
                .findByCoinIdAndDateBetweenOrderByDate(coin, points.getFirst().date(), points.getLast().date())
                .stream().collect(Collectors.toMap(ScoreRecord::getDate, Function.identity()));
        List<ScoreRecord> toSave = new ArrayList<>(points.size());
        for (ScorePoint p : points) {
            ScoreRecord r = existing.get(p.date());
            if (r == null) {
                r = new ScoreRecord(coin, p);
            } else {
                r.update(p);
            }
            toSave.add(r);
        }
        repository.saveAll(toSave);
    }

    @Transactional(readOnly = true)
    public List<ScoreRecord> coinHistory(String coinId, LocalDate from) {
        return repository.findByCoinIdAndDateGreaterThanEqualOrderByDate(coinId, from);
    }

    @Transactional(readOnly = true)
    public List<MarketScoreDay> marketHistory(LocalDate from) {
        return repository.marketAverageSince(from);
    }

    /** Desde quando a moeda está na fase do registro mais recente, e qual era a anterior. */
    public static PhaseStatus phaseStatusOf(List<ScoreRecord> history) {
        if (history.isEmpty()) return null;
        MarketPhase current = history.getLast().getPhase();
        LocalDate since = history.getLast().getDate();
        for (int i = history.size() - 1; i >= 0; i--) {
            ScoreRecord r = history.get(i);
            if (r.getPhase() != current) {
                return new PhaseStatus(since, r.getPhase());
            }
            since = r.getDate();
        }
        return new PhaseStatus(since, null);
    }
}
