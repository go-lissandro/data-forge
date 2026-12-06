package dev.lissandro.dataforge.service;

import dev.lissandro.dataforge.analysis.MarketPhase;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Visão geral do mercado: média dos Bull Scores das moedas analisadas.
 *
 * @param failures moedas que falharam na última atualização, com o motivo
 */
public record MarketOverview(
        String source,
        Instant updatedAt,
        int coinsAnalyzed,
        int averageScore,
        MarketPhase phase,
        String phaseLabel,
        String phaseDescription,
        Map<MarketPhase, Long> phaseCount,
        List<String> failures) {
}
