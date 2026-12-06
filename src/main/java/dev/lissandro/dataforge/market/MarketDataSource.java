package dev.lissandro.dataforge.market;

import java.util.List;

/** Fonte de histórico diário de preços. */
public interface MarketDataSource {

    /**
     * Histórico diário, do dia mais antigo para o mais recente.
     *
     * @param coinId id da moeda (padrão da CoinGecko)
     * @param days   quantidade de dias
     */
    List<PricePoint> dailyHistory(String coinId, int days);

    /** Nome curto da fonte, mostrado no painel. */
    String name();
}
