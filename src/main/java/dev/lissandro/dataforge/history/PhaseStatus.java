package dev.lissandro.dataforge.history;

import dev.lissandro.dataforge.analysis.MarketPhase;

import java.time.LocalDate;

/**
 * Há quanto tempo a moeda está na fase atual.
 *
 * @param since         primeiro dia seguido na fase atual (dentro do histórico guardado)
 * @param previousPhase fase anterior, ou null se o histórico guardado não mostra outra
 */
public record PhaseStatus(LocalDate since, MarketPhase previousPhase) {
}
