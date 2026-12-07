package dev.lissandro.dataforge.alert;

import dev.lissandro.dataforge.analysis.CoinAnalysis;
import dev.lissandro.dataforge.analysis.MarketPhase;
import dev.lissandro.dataforge.cycle.CycleSnapshot;
import dev.lissandro.dataforge.service.CoinReport;
import dev.lissandro.dataforge.service.MarketOverview;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

final class Fixtures {

    private Fixtures() {
    }

    static CoinReport coin(String id, int score, MarketPhase phase, double rsi, boolean golden) {
        CoinAnalysis a = new CoinAnalysis(id, LocalDate.of(2026, 12, 7), 100, 90, 110, rsi, -5, -20, 40, -18,
                golden, score, phase, new CoinAnalysis.ScoreComponents(0, 0, 0, 0), rsi < 25, List.of(), List.of());
        return new CoinReport(a, null, null, null);
    }

    static MarketOverview market(int avg, MarketPhase phase, Integer fearGreed) {
        CycleSnapshot cycle = fearGreed == null ? null : new CycleSnapshot(LocalDate.of(2026, 12, 7), fearGreed,
                "Medo extremo", 12.0, 58.1, 0.5, fearGreed <= 15, List.of());
        return new MarketOverview("binance", Instant.parse("2026-12-07T12:00:00Z"), 3, avg, -4, phase,
                phase.getLabel(), phase.getDescription(), Map.of(), cycle, List.of());
    }
}
