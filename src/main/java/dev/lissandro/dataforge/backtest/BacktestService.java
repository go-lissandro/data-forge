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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Calcula o Bull Score de todos os dias desde que a moeda existe na fonte e mede o que o preço fez
 * depois de cada fase e de cada zona de extremo. Resultado guardado em memória até virar o dia.
 */
@Service
public class BacktestService {

    private static final Logger log = LoggerFactory.getLogger(BacktestService.class);

    /** Primeiro dia de dados na Binance (BTCUSDT começa em 17/08/2017). */
    static final LocalDate EARLIEST = LocalDate.of(2017, 8, 1);
    /** Divisão dos períodos: o primeiro foi o usado na pesquisa de calibração; o segundo, não. */
    static final LocalDate SPLIT = LocalDate.of(2023, 1, 1);
    /** Dias de intervalo para considerar dois dias de sinal como episódios diferentes. */
    static final int EPISODE_GAP_DAYS = 30;
    /** Mínimo de dias com sinal para medir o excesso numa moeda (tabela de consistência). */
    static final int MIN_DAYS = 20;
    static final int FEAR_GREED_EXTREME = 15;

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

    /** Sinais medidos: fases e zonas de extremo. */
    record Signal(String code, String label, Predicate<Day> test) {
    }

    /** Um dia do backtest com o Fear &amp; Greed daquele dia (null se não havia). */
    record Day(ScorePoint point, Integer fearGreed) {
    }

    static final List<Signal> EXTREMES = List.of(
            new Signal("RSI_LT_25", "RSI abaixo de 25 (sobrevenda extrema)",
                    d -> d.point().rsi14() < BullScoreCalculator.EXTREME_OVERSOLD_RSI),
            new Signal("FNG_LE_15", "Fear & Greed 15 ou menos (medo extremo)",
                    d -> d.fearGreed() != null && d.fearGreed() <= FEAR_GREED_EXTREME));

    static final List<Signal> CONSISTENCY_SIGNALS = List.of(
            new Signal("BULL", "Score 70 ou mais (Bull/Euforia)", d -> d.point().score() >= 70),
            new Signal("BEAR", "Score abaixo de 30 (Bear)", d -> d.point().score() < 30),
            EXTREMES.get(0),
            EXTREMES.get(1));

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
        List<FearGreedPoint> fearGreed = fearGreed(series.getFirst().date());
        BacktestResult result = analyze(coin.get().id(), source.name(), series, fearGreed);
        cache.put(coin.get().id(), result);
        return Optional.of(result);
    }

    /** Excesso de retorno de cada sinal em cada moeda configurada. */
    public ConsistencyReport consistency() {
        List<String> coins = new ArrayList<>();
        List<BacktestResult> results = new ArrayList<>();
        for (Coin c : properties.coins()) {
            try {
                run(c.id()).ifPresent(r -> {
                    coins.add(r.coinId());
                    results.add(r);
                });
            } catch (RuntimeException e) {
                log.warn("Backtest de {} indisponível para a consistência: {}", c.id(), e.getMessage());
            }
        }
        List<ConsistencyReport.Row> rows = new ArrayList<>();
        for (Signal s : CONSISTENCY_SIGNALS) {
            List<Double> excess = results.stream().map(r -> excessFor(r, s)).toList();
            int withData = (int) excess.stream().filter(e -> e != null).count();
            int positive = (int) excess.stream().filter(e -> e != null && e > 0).count();
            rows.add(new ConsistencyReport.Row(s.code(), s.label(), excess, positive, withData));
        }
        return new ConsistencyReport(coins, rows);
    }

    private static Double excessFor(BacktestResult r, Signal s) {
        List<Day> days = days(r.series(), r.fearGreed());
        SignalStats1 st = measure(days, s.test(), d -> true);
        return st.days >= MIN_DAYS ? st.excess90 : null;
    }

    static BacktestResult analyze(String coinId, String sourceName, List<ScorePoint> series, List<FearGreedPoint> fearGreed) {
        List<Day> days = days(series, fearGreed);
        LocalDate first = series.getFirst().date();
        LocalDate last = series.getLast().date();
        List<BacktestResult.Period> periods = new ArrayList<>();
        if (first.isBefore(SPLIT)) {
            periods.add(period(days, first.getYear() + "–2022", first, SPLIT.minusDays(1)));
        }
        if (!last.isBefore(SPLIT)) {
            LocalDate from = first.isBefore(SPLIT) ? SPLIT : first;
            periods.add(period(days, "2023 em diante", from, last));
        }
        List<BacktestResult.SignalStats> extremes = EXTREMES.stream()
                .map(s -> signalStats(days, s, periods))
                .toList();
        return new BacktestResult(coinId, sourceName, BullScoreCalculator.FORMULA_VERSION, first, last, series,
                phaseStats(days, d -> true),
                stats(days, null, d -> true, d -> true),
                periods, extremes, fearGreed);
    }

    private static List<Day> days(List<ScorePoint> series, List<FearGreedPoint> fearGreed) {
        Map<LocalDate, Integer> fg = fearGreed.stream()
                .collect(Collectors.toMap(FearGreedPoint::date, FearGreedPoint::value, (a, b) -> b));
        return series.stream().map(p -> new Day(p, fg.get(p.date()))).toList();
    }

    private static BacktestResult.Period period(List<Day> days, String label, LocalDate from, LocalDate to) {
        Predicate<Day> inPeriod = d -> !d.point().date().isBefore(from) && !d.point().date().isAfter(to);
        return new BacktestResult.Period(label, from, to, phaseStats(days, inPeriod), stats(days, null, d -> true, inPeriod));
    }

    private static List<BacktestResult.PhaseStats> phaseStats(List<Day> days, Predicate<Day> scope) {
        return Arrays.stream(MarketPhase.values())
                .map(p -> stats(days, p, d -> d.point().phase() == p, scope))
                .toList();
    }

    /**
     * Estatísticas dos dias que passam no filtro, dentro do escopo (período). Os retornos futuros
     * usam a série inteira, então um dia de dezembro de 2022 enxerga o preço de 2023.
     */
    static BacktestResult.PhaseStats stats(List<Day> days, MarketPhase phase, Predicate<Day> filter, Predicate<Day> scope) {
        List<Double> r30 = new ArrayList<>();
        List<Double> r90 = new ArrayList<>();
        List<Double> r180 = new ArrayList<>();
        int matched = 0;
        int inScope = 0;
        for (int i = 0; i < days.size(); i++) {
            Day d = days.get(i);
            if (!scope.test(d)) continue;
            inScope++;
            if (!filter.test(d)) continue;
            matched++;
            forward(days, i, 30).ifPresent(r30::add);
            forward(days, i, 90).ifPresent(r90::add);
            forward(days, i, 180).ifPresent(r180::add);
        }
        return new BacktestResult.PhaseStats(phase, matched, inScope == 0 ? 0 : (double) matched / inScope,
                median(r30), median(r90), median(r180),
                r90.isEmpty() ? null : r90.stream().filter(r -> r > 0).count() / (double) r90.size(),
                r90.stream().min(Double::compare).orElse(null));
    }

    private static BacktestResult.SignalStats signalStats(List<Day> days, Signal s, List<BacktestResult.Period> periods) {
        SignalStats1 all = measure(days, s.test(), d -> true);
        List<BacktestResult.SignalPeriod> byPeriod = periods.stream().map(p -> {
            SignalStats1 st = measure(days, s.test(),
                    d -> !d.point().date().isBefore(p.from()) && !d.point().date().isAfter(p.to()));
            return new BacktestResult.SignalPeriod(p.label(), st.days, st.episodes, st.median90, st.baseline90, st.excess90);
        }).toList();
        return new BacktestResult.SignalStats(s.code(), s.label(), all.days, all.episodes,
                all.median90, all.median180, all.positive90, all.baseline90, all.excess90, byPeriod);
    }

    /** Medidas de um sinal num escopo. */
    record SignalStats1(int days, int episodes, Double median90, Double median180, Double positive90,
                        Double baseline90, Double excess90) {
    }

    static SignalStats1 measure(List<Day> days, Predicate<Day> signal, Predicate<Day> scope) {
        List<Double> r90 = new ArrayList<>();
        List<Double> r180 = new ArrayList<>();
        List<Double> base90 = new ArrayList<>();
        int matched = 0;
        int episodes = 0;
        LocalDate lastSignal = null;
        for (int i = 0; i < days.size(); i++) {
            Day d = days.get(i);
            if (!scope.test(d)) continue;
            forward(days, i, 90).ifPresent(base90::add);
            if (!signal.test(d)) continue;
            matched++;
            if (lastSignal == null || ChronoUnit.DAYS.between(lastSignal, d.point().date()) > EPISODE_GAP_DAYS) {
                episodes++;
            }
            lastSignal = d.point().date();
            forward(days, i, 90).ifPresent(r90::add);
            forward(days, i, 180).ifPresent(r180::add);
        }
        Double m90 = median(r90);
        Double b90 = median(base90);
        return new SignalStats1(matched, episodes, m90, median(r180),
                r90.isEmpty() ? null : r90.stream().filter(r -> r > 0).count() / (double) r90.size(),
                b90, m90 == null || b90 == null ? null : m90 - b90);
    }

    private List<FearGreedPoint> fearGreed(LocalDate from) {
        if (!properties.cycleEnabled()) return List.of();
        return cycle.history(from).stream()
                .filter(r -> r.getFearGreed() != null)
                .map(r -> new FearGreedPoint(r.getDate(), r.getFearGreed(), r.getFearGreedLabel()))
                .toList();
    }

    /** Retorno em % do dia i até i+days, se a série chega lá. */
    static Optional<Double> forward(List<Day> days, int i, int horizon) {
        if (i + horizon >= days.size()) return Optional.empty();
        return Optional.of((days.get(i + horizon).point().price() / days.get(i).point().price() - 1) * 100);
    }

    static Double median(List<Double> values) {
        if (values.isEmpty()) return null;
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int n = sorted.size();
        return n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2;
    }
}
