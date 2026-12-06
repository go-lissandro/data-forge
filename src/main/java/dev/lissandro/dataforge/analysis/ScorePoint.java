package dev.lissandro.dataforge.analysis;

import java.time.LocalDate;

/** Score de uma moeda num dia, calculado só com os preços até aquele dia. */
public record ScorePoint(LocalDate date, double price, int score, MarketPhase phase,
                         double rsi14, double distanceFromSma200, double drawdownFromHigh) {

    public static ScorePoint of(CoinAnalysis a) {
        return new ScorePoint(a.asOf(), a.price(), a.score(), a.phase(), a.rsi14(),
                a.distanceFromSma200(), a.drawdownFromHigh());
    }
}
