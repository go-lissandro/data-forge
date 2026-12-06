package dev.lissandro.dataforge.cycle;

import com.fasterxml.jackson.databind.JsonNode;
import dev.lissandro.dataforge.config.DataForgeProperties;
import dev.lissandro.dataforge.market.MarketDataException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Busca os indicadores de ciclo: Fear &amp; Greed (alternative.me) e dominância do BTC (CoinGecko /global). */
@Component
public class CycleClient {

    private final RestClient fearGreed;
    private final RestClient coinGecko;

    public CycleClient(RestClient.Builder builder, DataForgeProperties properties) {
        this.fearGreed = builder.clone().baseUrl(properties.fearGreed().baseUrl()).build();
        RestClient.Builder cg = builder.clone().baseUrl(properties.coingecko().baseUrl());
        String key = properties.coingecko().apiKey();
        if (key != null && !key.isBlank()) cg = cg.defaultHeader("x-cg-demo-api-key", key);
        this.coinGecko = cg.build();
    }

    /** Últimos {@code days} dias do Fear &amp; Greed (0 = histórico inteiro, desde 2018). */
    public List<FearGreedPoint> fearGreed(int days) {
        try {
            return parseFearGreed(fearGreed.get().uri("/fng/?limit={n}", days).retrieve().body(JsonNode.class));
        } catch (RestClientException e) {
            throw new MarketDataException("Falha ao buscar o Fear & Greed: " + e.getMessage(), e);
        }
    }

    /** Dominância atual do BTC, em % da capitalização total do mercado cripto. */
    public double btcDominance() {
        try {
            return parseDominance(coinGecko.get().uri("/global").retrieve().body(JsonNode.class));
        } catch (RestClientException e) {
            throw new MarketDataException("Falha ao buscar a dominância do BTC: " + e.getMessage(), e);
        }
    }

    static List<FearGreedPoint> parseFearGreed(JsonNode body) {
        if (body == null || !body.has("data")) {
            throw new MarketDataException("Resposta do Fear & Greed sem dados");
        }
        List<FearGreedPoint> points = new ArrayList<>();
        for (JsonNode d : body.get("data")) {
            points.add(new FearGreedPoint(
                    Instant.ofEpochSecond(d.get("timestamp").asLong()).atZone(ZoneOffset.UTC).toLocalDate(),
                    d.get("value").asInt(),
                    d.get("value_classification").asText()));
        }
        points.sort(Comparator.comparing(FearGreedPoint::date));
        return points;
    }

    static double parseDominance(JsonNode body) {
        JsonNode btc = body == null ? null : body.path("data").path("market_cap_percentage").get("btc");
        if (btc == null || !btc.isNumber()) {
            throw new MarketDataException("Resposta da CoinGecko /global sem dominância do BTC");
        }
        return btc.asDouble();
    }
}
