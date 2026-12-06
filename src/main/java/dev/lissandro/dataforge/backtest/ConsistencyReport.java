package dev.lissandro.dataforge.backtest;

import java.util.List;

/**
 * Para cada sinal, se ele foi "melhor que um dia qualquer" em cada moeda. Um sinal que funciona de
 * verdade deveria ter excesso positivo (ou negativo, para sinais de risco) na maioria das moedas e
 * nos dois períodos.
 */
public record ConsistencyReport(List<String> coins, List<Row> rows) {

    /**
     * @param excess90d excesso de retorno mediano em 90 dias por moeda, na ordem de {@code coins}
     *                  (null se a moeda não teve dias suficientes com o sinal)
     * @param coinsPositive moedas com excesso positivo
     * @param coinsWithData moedas com dias suficientes para medir
     */
    public record Row(String code, String label, List<Double> excess90d, int coinsPositive, int coinsWithData) {
    }
}
