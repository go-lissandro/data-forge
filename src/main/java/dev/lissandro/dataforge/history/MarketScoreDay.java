package dev.lissandro.dataforge.history;

import java.time.LocalDate;

/** Score médio do mercado num dia. */
public record MarketScoreDay(LocalDate date, double averageScore, long coins) {
}
