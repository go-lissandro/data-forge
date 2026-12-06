package dev.lissandro.dataforge.cycle;

import dev.lissandro.dataforge.config.DataForgeProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Atualiza e interpreta os indicadores de ciclo. Falhas aqui nunca derrubam a análise principal. */
@Service
public class CycleService {

    private static final Logger log = LoggerFactory.getLogger(CycleService.class);

    private final CycleClient client;
    private final CycleRecordRepository repository;
    private final DataForgeProperties properties;
    private final Clock clock;

    public CycleService(CycleClient client, CycleRecordRepository repository,
                        DataForgeProperties properties, Clock clock) {
        this.client = client;
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Busca os indicadores e grava. Na primeira vez, traz o histórico inteiro do Fear &amp; Greed.
     * Sem transação única de propósito: se um indicador falhar, o outro ainda é gravado.
     */
    public List<String> refresh() {
        if (!properties.cycleEnabled()) return List.of();
        List<String> failures = new ArrayList<>();
        try {
            int days = repository.countByFearGreedNotNull() < 30 ? 0 : 10;
            saveFearGreed(client.fearGreed(days));
        } catch (RuntimeException e) {
            log.warn("Fear & Greed indisponível: {}", e.getMessage());
            failures.add("Fear & Greed: " + e.getMessage());
        }
        try {
            LocalDate today = LocalDate.now(clock);
            CycleRecord r = repository.findById(today).orElseGet(() -> new CycleRecord(today));
            // uma vez por dia basta, e poupa o limite de requisições da CoinGecko grátis
            if (r.getBtcDominance() == null) {
                r.setBtcDominance(client.btcDominance());
                repository.save(r);
            }
        } catch (RuntimeException e) {
            log.warn("Dominância do BTC indisponível: {}", e.getMessage());
            failures.add("Dominância do BTC: " + e.getMessage());
        }
        return failures;
    }

    private void saveFearGreed(List<FearGreedPoint> points) {
        if (points.isEmpty()) return;
        Map<LocalDate, CycleRecord> existing = repository
                .findByDateGreaterThanEqualOrderByDate(points.getFirst().date()).stream()
                .collect(Collectors.toMap(CycleRecord::getDate, Function.identity()));
        List<CycleRecord> toSave = new ArrayList<>();
        for (FearGreedPoint p : points) {
            CycleRecord r = existing.getOrDefault(p.date(), new CycleRecord(p.date()));
            r.setFearGreed(p.value(), p.label());
            toSave.add(r);
        }
        repository.saveAll(toSave);
    }

    @Transactional(readOnly = true)
    public CycleSnapshot current() {
        LocalDate today = LocalDate.now(clock);
        return snapshot(repository.findByDateGreaterThanEqualOrderByDate(today.minusDays(40)), today);
    }

    @Transactional(readOnly = true)
    public List<CycleRecord> history(LocalDate from) {
        return repository.findByDateGreaterThanEqualOrderByDate(from);
    }

    static CycleSnapshot snapshot(List<CycleRecord> recent, LocalDate today) {
        CycleRecord lastFg = recent.reversed().stream().filter(r -> r.getFearGreed() != null).findFirst().orElse(null);
        CycleRecord lastDom = recent.reversed().stream().filter(r -> r.getBtcDominance() != null).findFirst().orElse(null);
        if (lastFg == null && lastDom == null) return null;

        Double fgAvg = recent.stream()
                .filter(r -> r.getFearGreed() != null && !r.getDate().isBefore(today.minusDays(29)))
                .mapToInt(CycleRecord::getFearGreed).average().stream().boxed().findFirst().orElse(null);
        Double domChange = null;
        if (lastDom != null) {
            domChange = recent.stream()
                    .filter(r -> r.getBtcDominance() != null && !r.getDate().isAfter(lastDom.getDate().minusDays(30)))
                    .reduce((a, b) -> b)
                    .map(old -> lastDom.getBtcDominance() - old.getBtcDominance())
                    .orElse(null);
        }

        Integer fg = lastFg == null ? null : lastFg.getFearGreed();
        Double dom = lastDom == null ? null : lastDom.getBtcDominance();
        return new CycleSnapshot(today, fg, lastFg == null ? null : translate(lastFg.getFearGreedLabel()),
                fgAvg, dom, domChange, fg != null && fg <= 15, readings(fg, fgAvg, dom, domChange));
    }

    static List<String> readings(Integer fg, Double fgAvg, Double dom, Double domChange) {
        List<String> r = new ArrayList<>();
        if (fg != null) {
            if (fg <= 15) r.add("Medo extremo (15 ou menos): zona de extremo. No histórico desde 2018, o que veio depois variou muito; veja o backtest");
            else if (fg <= 25) r.add("Medo extremo: o mercado está muito pessimista");
            else if (fg <= 45) r.add("Medo: o mercado ainda está desconfiado");
            else if (fg < 55) r.add("Sentimento neutro");
            else if (fg < 75) r.add("Ganância: o otimismo está crescendo");
            else r.add("Ganância extrema: o mercado está muito otimista");
            if (fgAvg != null && Math.abs(fg - fgAvg) >= 15) {
                r.add(fmt("Fear & Greed %s da média de 30 dias (%.0f)", fg > fgAvg ? "bem acima" : "bem abaixo", fgAvg));
            }
        }
        if (dom != null) {
            if (domChange != null && domChange <= -2) {
                r.add(fmt("Dominância do BTC caiu %.1f pontos em 30 dias: dinheiro indo para altcoins", -domChange));
            } else if (domChange != null && domChange >= 2) {
                r.add(fmt("Dominância do BTC subiu %.1f pontos em 30 dias: o Bitcoin lidera, altcoins ficam para trás", domChange));
            } else if (dom >= 55) {
                r.add(fmt("Dominância do BTC alta (%.1f%%): ainda não é temporada de altcoins", dom));
            } else if (dom <= 45) {
                r.add(fmt("Dominância do BTC baixa (%.1f%%): clima de temporada de altcoins", dom));
            } else {
                r.add(fmt("Dominância do BTC em %.1f%%", dom));
            }
        }
        return r;
    }

    static String translate(String label) {
        return switch (Objects.requireNonNullElse(label, "")) {
            case "Extreme Fear" -> "Medo extremo";
            case "Fear" -> "Medo";
            case "Neutral" -> "Neutro";
            case "Greed" -> "Ganância";
            case "Extreme Greed" -> "Ganância extrema";
            default -> label;
        };
    }

    private static String fmt(String pattern, Object... args) {
        return String.format(Locale.forLanguageTag("pt-BR"), pattern, args);
    }
}
