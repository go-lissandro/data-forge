package dev.lissandro.dataforge.service;

import java.util.List;

/**
 * Publicado ao fim de cada atualização.
 *
 * @param complete todas as moedas configuradas foram analisadas (sem isso, a média do mercado
 *                 muda só porque faltou alguma moeda, e não deve gerar alerta de fase do mercado)
 */
public record MarketRefreshed(List<CoinReport> coins, MarketOverview overview, boolean complete) {
}
