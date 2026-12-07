package dev.lissandro.dataforge.alert;

import dev.lissandro.dataforge.analysis.CoinAnalysis;
import dev.lissandro.dataforge.cycle.CycleSnapshot;
import dev.lissandro.dataforge.service.AnalysisService;
import dev.lissandro.dataforge.service.CoinReport;
import dev.lissandro.dataforge.service.MarketOverview;
import dev.lissandro.dataforge.service.MarketRefreshed;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import static dev.lissandro.dataforge.alert.MessageFormat.coinName;
import static dev.lissandro.dataforge.alert.MessageFormat.escape;
import static dev.lissandro.dataforge.alert.MessageFormat.fmt;

/**
 * Alertas no Telegram: avisos na hora (depois de cada atualização) e um resumo diário.
 * Desligado enquanto TELEGRAM_BOT_TOKEN e TELEGRAM_CHAT_ID não estiverem definidos.
 */
@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);
    static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final Duration TEST_INTERVAL = Duration.ofMinutes(1);

    private final TelegramClient telegram;
    private final AlertStateRepository states;
    private final AnalysisService analysis;
    private final TelegramProperties properties;
    private final Clock clock;
    private volatile Instant lastTest = Instant.EPOCH;

    public AlertService(TelegramClient telegram, AlertStateRepository states, AnalysisService analysis,
                        TelegramProperties properties, Clock clock) {
        this.telegram = telegram;
        this.states = states;
        this.analysis = analysis;
        this.properties = properties;
        this.clock = clock;
    }

    public boolean enabled() {
        return telegram.enabled();
    }

    @EventListener
    public void onRefresh(MarketRefreshed event) {
        if (!enabled()) return;
        try {
            checkAndSend(event);
        } catch (RuntimeException e) {
            log.warn("Alertas não enviados: {}", e.getMessage());
        }
    }

    /**
     * Detecta os eventos e envia. O estado só é gravado depois do envio dar certo: se o Telegram
     * falhar, os mesmos alertas são tentados de novo na próxima atualização.
     */
    synchronized List<AlertEvent> checkAndSend(MarketRefreshed event) {
        MarketOverview overview = event.overview();
        if (!event.complete()) {
            // sem todas as moedas, a média do mercado não é comparável: não mexe na fase do mercado
            overview = new MarketOverview(overview.source(), overview.updatedAt(), overview.coinsAnalyzed(),
                    overview.averageScore(), overview.averageScoreChange30d(), null, null, null,
                    overview.phaseCount(), overview.cycle(), overview.failures());
        }
        AlertDetector.Result result = new AlertDetector(AlertDetector.index(states.findAll()), Instant.now(clock))
                .detect(event.coins(), overview);
        if (!result.events().isEmpty()) {
            telegram.send(alertMessage(result.events()));
            log.info("{} alerta(s) enviados ao Telegram", result.events().size());
        }
        states.saveAll(result.changedStates());
        return result.events();
    }

    String alertMessage(List<AlertEvent> events) {
        String body = events.stream().map(AlertEvent::text).collect(Collectors.joining("\n\n"));
        return body + panelLink();
    }

    /** Resumo diário às 9h de Brasília (configurável em dataforge.telegram.digest-cron). */
    @Scheduled(cron = "${dataforge.telegram.digest-cron:0 0 9 * * *}", zone = "America/Sao_Paulo")
    public void scheduledDigest() {
        if (!enabled()) return;
        try {
            sendDigest();
        } catch (RuntimeException e) {
            log.warn("Resumo diário não enviado: {}", e.getMessage());
        }
    }

    public void sendDigest() {
        MarketOverview overview = analysis.overview();
        if (overview.phase() == null) {
            log.info("Resumo diário pulado: ainda não há análise");
            return;
        }
        telegram.send(digest(overview, analysis.coins()));
    }

    String digest(MarketOverview o, List<CoinReport> coins) {
        LocalDate today = LocalDate.now(clock.withZone(BRASILIA));
        List<String> lines = new ArrayList<>();
        lines.add(fmt("☀️ <b>Data Forge · %s</b>", today.format(DateTimeFormatter.ofPattern("dd/MM"))));
        lines.add("");
        String change = o.averageScoreChange30d() == null ? "" : fmt(" (%+d em 30 dias)", o.averageScoreChange30d());
        lines.add(fmt("%s Mercado: <b>%s</b> · score médio %d%s",
                MessageFormat.icon(o.phase()), escape(o.phase().getLabel()), o.averageScore(), change));

        CycleSnapshot c = o.cycle();
        if (c != null) {
            List<String> parts = new ArrayList<>();
            if (c.fearGreed() != null) parts.add(fmt("Fear &amp; Greed %d (%s)", c.fearGreed(), escape(c.fearGreedLabel())));
            if (c.btcDominance() != null) parts.add(fmt("dominância do BTC %.1f%%", c.btcDominance()));
            if (!parts.isEmpty()) lines.add(String.join(" · ", parts));
        }

        List<CoinReport> sorted = coins.stream()
                .sorted(Comparator.comparingInt((CoinReport r) -> r.analysis().score()).reversed()).toList();
        int n = Math.min(3, sorted.size());
        lines.add("");
        lines.add("💪 Mais fortes: " + scores(sorted.subList(0, n)));
        if (sorted.size() > n) {
            lines.add("🥶 Mais fracas: " + scores(sorted.reversed().subList(0, Math.min(n, sorted.size() - n))));
        }

        List<String> extremes = new ArrayList<>(coins.stream().map(CoinReport::analysis)
                .filter(CoinAnalysis::extremeOversold)
                .map(a -> fmt("%s (RSI %.0f)", coinName(a.coinId()), a.rsi14())).toList());
        if (c != null && c.extremeFear()) extremes.add(fmt("Fear &amp; Greed (%d)", c.fearGreed()));
        if (!extremes.isEmpty()) lines.add("🟣 Zonas de extremo: " + String.join(", ", extremes));
        if (!o.failures().isEmpty()) lines.add(fmt("⚠️ %d falha(s) na última atualização", o.failures().size()));
        return String.join("\n", lines) + panelLink();
    }

    private static String scores(List<CoinReport> reports) {
        return reports.stream().map(r -> fmt("%s %d", coinName(r.analysis().coinId()), r.analysis().score()))
                .collect(Collectors.joining(" · "));
    }

    private String panelLink() {
        String url = properties.publicUrl();
        if (url == null || url.isBlank()) return "";
        return fmt("\n\n<a href=\"%s\">Abrir painel →</a>", escape(url).replace("\"", "&quot;"));
    }

    /**
     * Mensagem de teste, para conferir a configuração. Limitada a uma por minuto, porque o
     * endpoint não tem login.
     */
    public void sendTest() {
        if (!enabled()) throw new IllegalStateException("Telegram não configurado: defina TELEGRAM_BOT_TOKEN e TELEGRAM_CHAT_ID");
        Instant now = Instant.now(clock);
        if (now.isBefore(lastTest.plus(TEST_INTERVAL))) {
            throw new IllegalStateException("Aguarde um minuto entre mensagens de teste");
        }
        lastTest = now;
        telegram.send("✅ <b>Data Forge conectado.</b> Os alertas vão chegar aqui." + panelLink());
    }
}
