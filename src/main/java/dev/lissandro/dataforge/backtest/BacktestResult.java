package dev.lissandro.dataforge.backtest;

import dev.lissandro.dataforge.analysis.MarketPhase;
import dev.lissandro.dataforge.analysis.ScorePoint;
import dev.lissandro.dataforge.cycle.FearGreedPoint;

import java.time.LocalDate;
import java.util.List;

/**
 * Resultado do backtest de uma moeda. Retornos em %, sempre a MEDIANA dos dias (em cripto, poucos
 * dias extremos distorcem a média). Campos nulos = dias insuficientes.
 *
 * @param series    score de cada dia, calculado só com o passado daquele dia
 * @param stats     o que aconteceu com o preço depois de cada fase, no período todo
 * @param baseline  o mesmo cálculo para todos os dias ("comprar num dia qualquer")
 * @param periods   as mesmas estatísticas separadas em dois períodos, para ver se o padrão se repete
 * @param extremes  zonas de extremo (RSI &lt; 25, Fear &amp; Greed ≤ 15) e o que veio depois delas
 * @param fearGreed histórico do Fear &amp; Greed no mesmo período (vazio se indisponível)
 */
public record BacktestResult(
        String coinId,
        String source,
        int formulaVersion,
        LocalDate from,
        LocalDate to,
        List<ScorePoint> series,
        List<PhaseStats> stats,
        PhaseStats baseline,
        List<Period> periods,
        List<SignalStats> extremes,
        List<FearGreedPoint> fearGreed) {

    /**
     * @param share       fração dos dias nessa fase (0 a 1)
     * @param positive90d fração dos dias em que o preço estava mais alto 90 dias depois
     * @param worst90d    pior retorno em 90 dias a partir de um dia nessa fase
     */
    public record PhaseStats(MarketPhase phase, int days, double share,
                             Double median30d, Double median90d, Double median180d,
                             Double positive90d, Double worst90d) {
    }

    public record Period(String label, LocalDate from, LocalDate to, List<PhaseStats> stats, PhaseStats baseline) {
    }

    /**
     * Estatísticas de uma zona de extremo.
     *
     * @param episodes        quantos episódios separados (dias seguidos ou com menos de 30 dias de intervalo
     *                        contam como um só). É o tamanho real da amostra: 60 dias em 2 episódios dizem pouco.
     * @param excess90d       mediana em 90 dias da zona menos a mediana de todos os dias (o "a mais")
     * @param byPeriod        o mesmo, separado nos dois períodos do backtest
     */
    public record SignalStats(String code, String label, int days, int episodes,
                              Double median90d, Double median180d, Double positive90d,
                              Double baselineMedian90d, Double excess90d,
                              List<SignalPeriod> byPeriod) {
    }

    public record SignalPeriod(String label, int days, int episodes, Double median90d,
                               Double baselineMedian90d, Double excess90d) {
    }
}
