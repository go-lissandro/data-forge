package dev.lissandro.dataforge.market;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * Preços reais da Binance (velas diárias do endpoint público klines, sem chave).
 * Busca em páginas de 1000 dias, então serve tanto para o dia a dia quanto para o backtest.
 */
public class BinanceDataSource implements MarketDataSource {

    private static final int PAGE = 1000;
    private static final long DAY_MS = 86_400_000L;

    private final RestClient client;
    private final Clock clock;

    public BinanceDataSource(RestClient.Builder builder, String baseUrl, Clock clock) {
        this.client = builder.baseUrl(baseUrl).build();
        this.clock = clock;
    }

    @Override
    public List<PricePoint> dailyHistory(Coin coin, int days) {
        long now = clock.millis();
        long start = now - (long) days * DAY_MS;
        List<PricePoint> points = new ArrayList<>();
        while (start < now) {
            JsonNode page = fetch(coin, start);
            List<PricePoint> parsed = parse(page);
            if (parsed.isEmpty()) break;
            points.addAll(parsed);
            if (parsed.size() < PAGE) break;
            start = parsed.getLast().date().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        }
        if (points.isEmpty()) {
            throw new MarketDataException("Binance não devolveu preços para " + coin.symbol());
        }
        return points;
    }

    private JsonNode fetch(Coin coin, long startMillis) {
        try {
            return client.get()
                    .uri("/api/v3/klines?symbol={s}&interval=1d&limit={l}&startTime={t}", coin.symbol(), PAGE, startMillis)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException e) {
            throw new MarketDataException("Falha ao buscar " + coin.symbol() + " na Binance: " + e.getMessage(), e);
        }
    }

    /** Cada vela é [abertura_ms, abertura, máxima, mínima, fechamento, ...]; usamos o fechamento. */
    static List<PricePoint> parse(JsonNode body) {
        if (body == null || !body.isArray()) {
            throw new MarketDataException("Resposta inesperada da Binance: " + body);
        }
        List<PricePoint> points = new ArrayList<>(body.size());
        for (JsonNode candle : body) {
            LocalDate day = Instant.ofEpochMilli(candle.get(0).asLong()).atZone(ZoneOffset.UTC).toLocalDate();
            points.add(new PricePoint(day, Double.parseDouble(candle.get(4).asText())));
        }
        return points;
    }

    @Override
    public String name() {
        return "binance";
    }
}
