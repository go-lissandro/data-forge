package dev.lissandro.dataforge.service;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import dev.lissandro.dataforge.analysis.CoinAnalysis;
import dev.lissandro.dataforge.analysis.MarketPhase;

import java.time.LocalDate;

/**
 * Análise de hoje + contexto do histórico guardado.
 *
 * @param phaseSince    desde quando a moeda está na fase atual
 * @param previousPhase fase anterior (null se o histórico não mostra outra)
 * @param scoreChange30d variação do score em relação a 30 dias atrás (null sem histórico)
 */
public record CoinReport(
        @JsonUnwrapped CoinAnalysis analysis,
        LocalDate phaseSince,
        MarketPhase previousPhase,
        Integer scoreChange30d) {
}
