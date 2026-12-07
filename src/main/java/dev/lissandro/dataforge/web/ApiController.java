package dev.lissandro.dataforge.web;

import dev.lissandro.dataforge.alert.AlertService;
import dev.lissandro.dataforge.backtest.BacktestResult;
import dev.lissandro.dataforge.backtest.BacktestService;
import dev.lissandro.dataforge.backtest.ConsistencyReport;
import dev.lissandro.dataforge.cycle.CycleRecord;
import dev.lissandro.dataforge.cycle.CycleService;
import dev.lissandro.dataforge.history.HistoryService;
import dev.lissandro.dataforge.history.MarketScoreDay;
import dev.lissandro.dataforge.history.ScoreRecord;
import dev.lissandro.dataforge.service.AnalysisService;
import dev.lissandro.dataforge.service.CoinReport;
import dev.lissandro.dataforge.service.MarketOverview;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
public class ApiController {

    private static final int MAX_DAYS = 3650;

    private final AnalysisService analysis;
    private final HistoryService history;
    private final CycleService cycle;
    private final BacktestService backtest;
    private final AlertService alerts;
    private final Clock clock;

    public ApiController(AnalysisService analysis, HistoryService history, CycleService cycle,
                         BacktestService backtest, AlertService alerts, Clock clock) {
        this.alerts = alerts;
        this.analysis = analysis;
        this.history = history;
        this.cycle = cycle;
        this.backtest = backtest;
        this.clock = clock;
    }

    /** Termômetro geral do mercado, com Fear &amp; Greed e dominância do BTC. */
    @GetMapping("/overview")
    public MarketOverview overview() {
        return analysis.overview();
    }

    /** Score médio do mercado por dia. */
    @GetMapping("/overview/history")
    public List<MarketScoreDay> overviewHistory(@RequestParam(defaultValue = "365") int days) {
        return history.marketHistory(since(days));
    }

    /** Todas as moedas, da mais forte para a mais fraca. */
    @GetMapping("/coins")
    public List<CoinReport> coins() {
        return analysis.coins();
    }

    @GetMapping("/coins/{id}")
    public ResponseEntity<CoinReport> coin(@PathVariable String id) {
        return ResponseEntity.of(analysis.coin(id));
    }

    /** Score guardado de uma moeda por dia. */
    @GetMapping("/coins/{id}/history")
    public List<ScoreRecord> coinHistory(@PathVariable String id, @RequestParam(defaultValue = "365") int days) {
        return history.coinHistory(id, since(days));
    }

    /** Fear &amp; Greed e dominância do BTC por dia. */
    @GetMapping("/cycle/history")
    public List<CycleRecord> cycleHistory(@RequestParam(defaultValue = "365") int days) {
        return cycle.history(since(days));
    }

    /** Para cada sinal, se ele foi melhor que um dia qualquer em cada moeda (roda o backtest de todas). */
    @GetMapping("/backtest/consistency")
    public ConsistencyReport consistency() {
        return backtest.consistency();
    }

    /** Score de todos os dias desde 2017 (ou desde que a moeda existe) e o que o preço fez depois de cada fase. */
    @GetMapping("/backtest/{id}")
    public ResponseEntity<BacktestResult> backtest(@PathVariable String id) {
        return ResponseEntity.of(backtest.run(id));
    }

    /** Força uma atualização agora. */
    @PostMapping("/refresh")
    public MarketOverview refresh() {
        return analysis.refresh();
    }

    private LocalDate since(int days) {
        return LocalDate.now(clock).minusDays(Math.max(1, Math.min(days, MAX_DAYS)));
    }

    /** Se os alertas no Telegram estão configurados. */
    @GetMapping("/alerts")
    public java.util.Map<String, Object> alertsStatus() {
        return java.util.Map.of("enabled", alerts.enabled());
    }

    /** Manda uma mensagem de teste para o Telegram (no máximo uma por minuto). */
    @PostMapping("/alerts/test")
    public ResponseEntity<java.util.Map<String, Object>> testAlert() {
        try {
            alerts.sendTest();
            return ResponseEntity.ok(java.util.Map.of("sent", true));
        } catch (RuntimeException e) {
            return ResponseEntity.status(alerts.enabled() ? 502 : 409)
                    .body(java.util.Map.of("sent", false, "error", String.valueOf(e.getMessage())));
        }
    }
}
