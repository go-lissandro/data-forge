package dev.lissandro.dataforge.market;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Dados SIMULADOS para rodar sem internet. Cada moeda tem um passeio aleatório próprio e
 * reproduzível (mesma moeda, mesmo dia = mesma série), com tendência e volatilidade diferentes,
 * para o painel mostrar fases variadas. Não use para decidir nada.
 */
public class DemoDataSource implements MarketDataSource {

    private final Clock clock;

    public DemoDataSource(Clock clock) {
        this.clock = clock;
    }

    @Override
    public List<PricePoint> dailyHistory(Coin coin, int days) {
        String coinId = coin.id();
        LocalDate today = LocalDate.now(clock);
        Random random = new Random(coinId.hashCode() * 31L + today.toEpochDay());
        double drift = (random.nextDouble() - 0.35) * 0.006;   // tendência diária: mais altas que baixas
        double vol = 0.02 + random.nextDouble() * 0.03;        // volatilidade diária de 2% a 5%
        double price = 1 + random.nextDouble() * 999;

        List<PricePoint> points = new ArrayList<>(days);
        for (int i = days - 1; i >= 0; i--) {
            price *= Math.exp(drift + vol * random.nextGaussian());
            points.add(new PricePoint(today.minusDays(i), price));
        }
        return points;
    }

    @Override
    public String name() {
        return "demo";
    }
}
