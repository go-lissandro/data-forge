package dev.lissandro.dataforge.analysis;

import java.time.LocalDate;
import java.util.List;

/**
 * Resultado da análise de uma moeda.
 *
 * @param score      Bull Score de 0 a 100
 * @param components quanto cada critério contribuiu para o score
 * @param extremeOversold RSI abaixo de 25 (zona de extremo; o backtest mostra o histórico dela)
 * @param signals    leitura em português dos pontos principais
 * @param history    últimos preços, para o gráfico do painel
 */
public record CoinAnalysis(
        String coinId,
        LocalDate asOf,
        double price,
        double sma50,
        double sma200,
        double rsi14,
        double change30d,
        double change90d,
        double drawdownFromHigh,
        double distanceFromSma200,
        boolean goldenCross,
        int score,
        MarketPhase phase,
        ScoreComponents components,
        boolean extremeOversold,
        List<String> signals,
        List<Double> history) {

    /** Pontos de cada critério (máximos: tendência 35, momentum 25, RSI 20, máxima 20). */
    public record ScoreComponents(double trend, double momentum, double rsi, double nearHigh) {
    }
}
