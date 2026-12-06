package dev.lissandro.dataforge.cycle;

import java.time.LocalDate;
import java.util.List;

/**
 * Leitura atual dos indicadores de ciclo. Campos nulos = indisponível.
 *
 * @param btcDominanceChange30d variação da dominância em pontos percentuais nos últimos 30 dias
 *                              (só aparece depois de 30 dias rodando, pois a CoinGecko grátis não dá histórico)
 * @param extremeFear           Fear &amp; Greed em 15 ou menos (zona de extremo; o backtest mostra o histórico dela)
 * @param readings              leitura em português
 */
public record CycleSnapshot(
        LocalDate date,
        Integer fearGreed,
        String fearGreedLabel,
        Double fearGreedAvg30d,
        Double btcDominance,
        Double btcDominanceChange30d,
        boolean extremeFear,
        List<String> readings) {
}
