package dev.lissandro.dataforge.backtest;

import dev.lissandro.dataforge.analysis.MarketPhase;
import dev.lissandro.dataforge.analysis.ScorePoint;
import dev.lissandro.dataforge.cycle.FearGreedPoint;

import java.time.LocalDate;
import java.util.List;

/**
 * Resultado do backtest de uma moeda.
 *
 * @param series   score de cada dia, calculado só com o passado daquele dia
 * @param stats    o que aconteceu com o preço depois de cada fase
 * @param baseline o mesmo cálculo para todos os dias (para comparar: "comprar em qualquer dia")
 * @param fearGreed histórico do Fear &amp; Greed no mesmo período (vazio se indisponível)
 */
public record BacktestResult(
        String coinId,
        String source,
        LocalDate from,
        LocalDate to,
        List<ScorePoint> series,
        List<PhaseStats> stats,
        PhaseStats baseline,
        List<FearGreedPoint> fearGreed) {

    /**
     * Retornos futuros médios a partir dos dias em uma fase. Retornos em %, null se não há dias suficientes.
     *
     * @param share        fração dos dias do backtest nessa fase (0 a 1)
     * @param positive90d  fração dos dias em que o preço estava mais alto 90 dias depois
     * @param worst90d     pior retorno em 90 dias a partir de um dia nessa fase
     */
    public record PhaseStats(MarketPhase phase, int days, double share,
                             Double avgReturn30d, Double avgReturn90d, Double avgReturn180d,
                             Double positive90d, Double worst90d) {
    }
}
