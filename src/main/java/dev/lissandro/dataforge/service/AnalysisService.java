package dev.lissandro.dataforge.service;

import dev.lissandro.dataforge.analysis.BullScoreCalculator;
import dev.lissandro.dataforge.analysis.CoinAnalysis;
import dev.lissandro.dataforge.analysis.MarketPhase;
import dev.lissandro.dataforge.config.DataForgeProperties;
import dev.lissandro.dataforge.market.MarketDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Busca os históricos, calcula as análises e guarda o último resultado em memória. */
@Service
public class AnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);

    private final MarketDataSource source;
    private final BullScoreCalculator calculator;
    private final DataForgeProperties properties;
    private final Clock clock;

    private volatile Snapshot snapshot = new Snapshot(List.of(), List.of(), null);

    public AnalysisService(MarketDataSource source, BullScoreCalculator calculator,
                           DataForgeProperties properties, Clock clock) {
        this.source = source;
        this.calculator = calculator;
        this.properties = properties;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void refreshOnStartup() {
        refresh();
    }

    @Scheduled(cron = "${dataforge.refresh-cron}", zone = "UTC")
    public void scheduledRefresh() {
        refresh();
    }

    /** Atualiza todas as moedas. Uma moeda que falha não derruba as outras. */
    public synchronized MarketOverview refresh() {
        List<CoinAnalysis> results = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        List<String> coins = properties.coins();
        for (int i = 0; i < coins.size(); i++) {
            String coin = coins.get(i);
            try {
                results.add(calculator.analyze(coin, source.dailyHistory(coin, properties.historyDays())));
            } catch (RuntimeException e) {
                log.warn("Não foi possível analisar {}: {}", coin, e.getMessage());
                failures.add(coin + ": " + e.getMessage());
            }
            pauseBetweenCoins(i, coins.size());
        }
        results.sort(Comparator.comparingInt(CoinAnalysis::score).reversed());
        snapshot = new Snapshot(List.copyOf(results), List.copyOf(failures), Instant.now(clock));
        log.info("Data Forge atualizado ({}): {} moedas, {} falhas", source.name(), results.size(), failures.size());
        return overview();
    }

    public List<CoinAnalysis> coins() {
        return snapshot.results();
    }

    public Optional<CoinAnalysis> coin(String coinId) {
        return snapshot.results().stream().filter(c -> c.coinId().equalsIgnoreCase(coinId)).findFirst();
    }

    public MarketOverview overview() {
        Snapshot s = snapshot;
        int avg = (int) Math.round(s.results().stream().mapToInt(CoinAnalysis::score).average().orElse(0));
        Map<MarketPhase, Long> count = new EnumMap<>(MarketPhase.class);
        count.putAll(s.results().stream().collect(Collectors.groupingBy(CoinAnalysis::phase, Collectors.counting())));
        MarketPhase phase = s.results().isEmpty() ? null : marketPhase(avg, count, s.results().size());
        return new MarketOverview(source.name(), s.updatedAt(), s.results().size(), avg, phase,
                phase == null ? null : phase.getLabel(), phase == null ? null : phase.getDescription(),
                count, s.failures());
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

    private record Snapshot(List<CoinAnalysis> results, List<String> failures, Instant updatedAt) {
    }
}
