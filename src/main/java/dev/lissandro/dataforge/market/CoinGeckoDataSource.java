package dev.lissandro.dataforge.market;

import com.fasterxml.jackson.databind.JsonNode;
import dev.lissandro.dataforge.config.DataForgeProperties;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Busca preços reais na API pública da CoinGecko (endpoint market_chart, intervalo diário).
 * O plano grátis limita o histórico a 365 dias e aceita poucas requisições por minuto.
 */
public class CoinGeckoDataSource implements MarketDataSource {

    private final RestClient client;
    private final String vsCurrency;

    public CoinGeckoDataSource(RestClient.Builder builder, DataForgeProperties properties) {
        DataForgeProperties.CoinGecko cfg = properties.coingecko();
        RestClient.Builder b = builder.baseUrl(cfg.baseUrl());
        if (cfg.apiKey() != null && !cfg.apiKey().isBlank()) {
            b = b.defaultHeader("x-cg-demo-api-key", cfg.apiKey());
        }
        this.client = b.build();
        this.vsCurrency = properties.vsCurrency();
    }

    @Override
    public List<PricePoint> dailyHistory(Coin coin, int days) {
        String coinId = coin.id();
        JsonNode body;
        try {
            body = client.get()
                    .uri("/coins/{id}/market_chart?vs_currency={vs}&days={days}&interval=daily",
                            coinId, vsCurrency, days)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException e) {
            throw new MarketDataException("Falha ao buscar " + coinId + " na CoinGecko: " + e.getMessage(), e);
        }
        return parse(coinId, body);
    }

    /** Converte {"prices": [[ms, preço], ...]} em um ponto por dia (fica o último preço de cada dia). */
    static List<PricePoint> parse(String coinId, JsonNode body) {
        if (body == null || !body.has("prices")) {
            throw new MarketDataException("Resposta da CoinGecko sem preços para " + coinId);
        }
        Map<LocalDate, Double> byDay = new LinkedHashMap<>();
        for (JsonNode pair : body.get("prices")) {
            LocalDate day = Instant.ofEpochMilli(pair.get(0).asLong()).atZone(ZoneOffset.UTC).toLocalDate();
            byDay.put(day, pair.get(1).asDouble());
        }
        return byDay.entrySet().stream()
                .map(e -> new PricePoint(e.getKey(), e.getValue()))
                .toList();
    }

    @Override
    public String name() {
        return "coingecko";
    }
}
