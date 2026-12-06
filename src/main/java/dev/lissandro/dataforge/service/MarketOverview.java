package dev.lissandro.dataforge.service;

import dev.lissandro.dataforge.analysis.MarketPhase;
import dev.lissandro.dataforge.cycle.CycleSnapshot;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Visão geral do mercado: média dos Bull Scores das moedas analisadas, mais os indicadores de ciclo.
 *
 * @param averageScoreChange30d variação do score médio em relação a 30 dias atrás (null sem histórico)
 * @param cycle                 Fear &amp; Greed e dominância do BTC (null se desligado ou indisponível)
 * @param failures              o que falhou na última atualização, com o motivo
 */
public record MarketOverview(
        String source,
        Instant updatedAt,
        int coinsAnalyzed,
        int averageScore,
        Integer averageScoreChange30d,
        MarketPhase phase,
        String phaseLabel,
        String phaseDescription,
        Map<MarketPhase, Long> phaseCount,
        CycleSnapshot cycle,
        List<String> failures) {
}
