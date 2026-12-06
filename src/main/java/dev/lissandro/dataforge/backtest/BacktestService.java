package dev.lissandro.dataforge.backtest;

import dev.lissandro.dataforge.analysis.BullScoreCalculator;
import dev.lissandro.dataforge.analysis.MarketPhase;
import dev.lissandro.dataforge.analysis.ScorePoint;
import dev.lissandro.dataforge.config.DataForgeProperties;
import dev.lissandro.dataforge.cycle.CycleService;
import dev.lissandro.dataforge.cycle.FearGreedPoint;
import dev.lissandro.dataforge.market.Coin;
import dev.lissandro.dataforge.market.MarketDataSource;
import dev.lissandro.dataforge.market.PricePoint;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Calcula o Bull Score de todos os dias desde que a moeda existe na fonte e mede o que o preço fez
 * depois de cada fase. Resultado guardado em memória até virar o dia.
 */
@Service
public class BacktestService {

    /** Primeiro dia de dados na Binance (BTCUSDT começa em 17/08/2017). */
    static final LocalDate EARLIEST = LocalDate.of(2017, 8, 1);

    private final MarketDataSource source;
    private final BullScoreCalculator calculator;
    private final CycleService cycle;
    private final DataForgeProperties properties;
    private final Clock clock;
    private final Map<String, BacktestResult> cache = new ConcurrentHashMap<>();

    public BacktestService(MarketDataSource source, BullScoreCalculator calculator, CycleService cycle,
                           DataForgeProperties properties, Clock clock) {
        this.source = source;
        this.calculator = calculator;
        this.cycle = cycle;
        this.properties = properties;
        this.clock = clock;
    }

    public Optional<BacktestResult> run(String coinId) {
        Optional<Coin> coin = properties.coins().stream().filter(c -> c.id().equalsIgnoreCase(coinId)).findFirst();
        if (coin.isEmpty()) return Optional.empty();
        LocalDate today = LocalDate.now(clock);
        BacktestResult cached = cache.get(coin.get().id());
        if (cached != null && cached.to().equals(today)) return Optional.of(cached);

        int days = (int) ChronoUnit.DAYS.between(EARLIEST, today);
        List<PricePoint> prices = source.dailyHistory(coin.get(), days);
        List<ScorePoint> series = calculator.scoreSeries(coin.get().id(), prices, prices.size());
        if (series.isEmpty()) {
            throw new IllegalArgumentException(coin.get().id() + ": histórico curto demais para backtest");
        }
        BacktestResult result = new BacktestResult(coin.get().id(), source.name(),
                series.getFirst().date(), series.getLast().date(), series,
                Arrays.stream(MarketPhase.values()).map(p -> stats(series, p, s -> s.phase() == p)).toList(),
                stats(series, null, s -> true),
                fearGreed(series.getFirst().date()));
        cache.put(coin.get().id(), result);
        return Optional.of(result);
    }

    private List<FearGreedPoint> fearGreed(LocalDate from) {
        if (!properties.cycleEnabled()) return List.of();
        return cycle.history(from).stream()
                .filter(r -> r.getFearGreed() != null)
                .map(r -> new FearGreedPoint(r.getDate(), r.getFearGreed(), r.getFearGreedLabel()))
                .toList();
    }

    static BacktestResult.PhaseStats stats(List<ScorePoint> series, MarketPhase phase, Predicate<ScorePoint> filter) {
        List<Double> r30 = new ArrayList<>();
        List<Double> r90 = new ArrayList<>();
        List<Double> r180 = new ArrayList<>();
        int days = 0;
        for (int i = 0; i < series.size(); i++) {
            ScorePoint p = series.get(i);
            if (!filter.test(p)) continue;
            days++;
            forward(series, i, 30).ifPresent(r30::add);
            forward(series, i, 90).ifPresent(r90::add);
            forward(series, i, 180).ifPresent(r180::add);
        }
        return new BacktestResult.PhaseStats(phase, days, (double) days / series.size(),
                avg(r30), avg(r90), avg(r180),
                r90.isEmpty() ? null : r90.stream().filter(r -> r > 0).count() / (double) r90.size(),
                r90.stream().min(Double::compare).orElse(null));
    }

    /** Retorno em % do dia i até i+days, se a série chega lá. */
    static Optional<Double> forward(List<ScorePoint> series, int i, int days) {
        if (i + days >= series.size()) return Optional.empty();
        return Optional.of((series.get(i + days).price() / series.get(i).price() - 1) * 100);
    }

    private static Double avg(List<Double> values) {
        return values.isEmpty() ? null : values.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
    }
}
