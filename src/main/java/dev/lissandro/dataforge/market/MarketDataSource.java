package dev.lissandro.dataforge.market;

import java.util.List;

/** Fonte de histórico diário de preços. */
public interface MarketDataSource {

    /**
     * Histórico diário, do dia mais antigo para o mais recente. O último ponto é o preço atual.
     *
     * @param days quantidade de dias; a fonte pode devolver menos se a moeda for mais nova
     */
    List<PricePoint> dailyHistory(Coin coin, int days);

    /** Nome curto da fonte, mostrado no painel. */
    String name();
}
