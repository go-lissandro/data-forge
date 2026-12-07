package dev.lissandro.dataforge.service;

import dev.lissandro.dataforge.analysis.BullScoreCalculator;
import dev.lissandro.dataforge.analysis.CoinAnalysis;
import dev.lissandro.dataforge.analysis.MarketPhase;
import dev.lissandro.dataforge.config.DataForgeProperties;
import dev.lissandro.dataforge.cycle.CycleService;
import dev.lissandro.dataforge.cycle.CycleSnapshot;
import dev.lissandro.dataforge.history.HistoryService;
import dev.lissandro.dataforge.history.MarketScoreDay;
import dev.lissandro.dataforge.history.PhaseStatus;
import dev.lissandro.dataforge.history.ScoreRecord;
import dev.lissandro.dataforge.market.Coin;
import dev.lissandro.dataforge.market.MarketDataSource;
import dev.lissandro.dataforge.market.PricePoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Busca os históricos, calcula as análises, grava no histórico e guarda o último resultado em memória. */
@Service
public class AnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);
    private static final int CONTEXT_DAYS = 400;

    private final MarketDataSource source;
    private final BullScoreCalculator calculator;
    private final HistoryService history;
    private final CycleService cycle;
    private final DataForgeProperties properties;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    private volatile Snapshot snapshot = new Snapshot(List.of(), List.of(), null, null, null);

    public AnalysisService(MarketDataSource source, BullScoreCalculator calculator, HistoryService history,
                           CycleService cycle, DataForgeProperties properties, Clock clock,
                           ApplicationEventPublisher events) {
        this.source = source;
        this.calculator = calculator;
        this.history = history;
        this.cycle = cycle;
        this.properties = properties;
        this.clock = clock;
        this.events = events;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void refreshOnStartup() {
        safeRefresh();
    }

    @Scheduled(cron = "${dataforge.refresh-cron}", zone = "UTC")
    public void scheduledRefresh() {
        safeRefresh();
    }

    /** Atualização automática: um erro inesperado vira log, nunca derruba a aplicação. */
    private void safeRefresh() {
        try {
            refresh();
        } catch (RuntimeException e) {
            log.error("Falha na atualização automática", e);
        }
    }

    /** Atualiza todas as moedas e os indicadores de ciclo. Uma falha não derruba o resto. */
    public synchronized MarketOverview refresh() {
        List<CoinReport> reports = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        List<Coin> coins = properties.coins();
        LocalDate today = LocalDate.now(clock);
        for (int i = 0; i < coins.size(); i++) {
            Coin coin = coins.get(i);
            try {
                List<PricePoint> prices = source.dailyHistory(coin, properties.historyDays());
                CoinAnalysis analysis = calculator.analyze(coin.id(), prices);
                history.record(analysis, prices);
                reports.add(report(analysis, today));
            } catch (RuntimeException e) {
                log.warn("Não foi possível analisar {}: {}", coin.id(), e.getMessage());
                failures.add(coin.id() + ": " + e.getMessage());
            }
            pauseBetweenCoins(i, coins.size());
        }
        failures.addAll(cycle.refresh());
        CycleSnapshot cycleNow = null;
        if (properties.cycleEnabled()) {
            try {
                cycleNow = cycle.current();
            } catch (RuntimeException e) {
                log.warn("Indicadores de ciclo indisponíveis: {}", e.getMessage());
                failures.add("Indicadores de ciclo: " + e.getMessage());
            }
        }
        reports.sort(Comparator.comparingInt((CoinReport r) -> r.analysis().score()).reversed());

        Integer marketChange = marketScoreChange(today);
        snapshot = new Snapshot(List.copyOf(reports), List.copyOf(failures), Instant.now(clock), marketChange, cycleNow);
        log.info("Data Forge atualizado ({}): {} moedas, {} falhas", source.name(), reports.size(), failures.size());
        MarketOverview overview = overview();
        events.publishEvent(new MarketRefreshed(snapshot.reports(), overview, reports.size() == coins.size()));
        return overview;
    }

    private CoinReport report(CoinAnalysis a, LocalDate today) {
        List<ScoreRecord> past = history.coinHistory(a.coinId(), today.minusDays(CONTEXT_DAYS));
        PhaseStatus status = HistoryService.phaseStatusOf(past);
        Integer change = past.stream()
                .filter(r -> !r.getDate().isAfter(today.minusDays(30)))
                .reduce((x, y) -> y)
                .map(old -> a.score() - old.getScore())
                .orElse(null);
        return new CoinReport(a, status == null ? null : status.since(),
                status == null ? null : status.previousPhase(), change);
    }

    private Integer marketScoreChange(LocalDate today) {
        List<MarketScoreDay> days = history.marketHistory(today.minusDays(31));
        if (days.size() < 2 || days.getFirst().date().isAfter(today.minusDays(29))) return null;
        return (int) Math.round(days.getLast().averageScore() - days.getFirst().averageScore());
    }

    public List<CoinReport> coins() {
        return snapshot.reports();
    }

    public Optional<CoinReport> coin(String coinId) {
        return snapshot.reports().stream().filter(c -> c.analysis().coinId().equalsIgnoreCase(coinId)).findFirst();
    }

    public MarketOverview overview() {
        Snapshot s = snapshot;
        List<CoinAnalysis> results = s.reports().stream().map(CoinReport::analysis).toList();
        int avg = (int) Math.round(results.stream().mapToInt(CoinAnalysis::score).average().orElse(0));
        Map<MarketPhase, Long> count = new EnumMap<>(MarketPhase.class);
        count.putAll(results.stream().collect(Collectors.groupingBy(CoinAnalysis::phase, Collectors.counting())));
        MarketPhase phase = results.isEmpty() ? null : marketPhase(avg, count, results.size());
        return new MarketOverview(source.name(), s.updatedAt(), results.size(), avg, s.marketChange(), phase,
                phase == null ? null : phase.getLabel(), phase == null ? null : phase.getDescription(),
                count, s.cycle(), s.failures());
    }

    /** Fase do mercado pela média; vira euforia se ao menos metade das moedas estiver em euforia. */
    static MarketPhase marketPhase(int averageScore, Map<MarketPhase, Long> count, int total) {
        if (count.getOrDefault(MarketPhase.EUFORIA, 0L) * 2 >= total) return MarketPhase.EUFORIA;
        if (averageScore < 30) return MarketPhase.BEAR;
        if (averageScore < 50) return MarketPhase.ACUMULACAO;
        if (averageScore < 70) return MarketPhase.BULL_INICIAL;
        return MarketPhase.BULL;
    }

    private void pauseBetweenCoins(int index, int total) {
        long pause = properties.coingecko() == null ? 0 : properties.coingecko().pauseMillis();
        if (pause <= 0 || index == total - 1 || !"coingecko".equals(source.name())) return;
        try {
            Thread.sleep(pause);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private record Snapshot(List<CoinReport> reports, List<String> failures, Instant updatedAt,
                            Integer marketChange, CycleSnapshot cycle) {
    }
}
