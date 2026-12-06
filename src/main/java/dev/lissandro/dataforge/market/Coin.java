package dev.lissandro.dataforge.market;

/**
 * Moeda acompanhada.
 *
 * @param id     id da CoinGecko (ex.: bitcoin); é também o id usado na API do Data Forge
 * @param symbol par na Binance (ex.: BTCUSDT)
 */
public record Coin(String id, String symbol) {
}
