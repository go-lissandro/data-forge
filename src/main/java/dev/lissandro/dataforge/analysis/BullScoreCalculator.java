package dev.lissandro.dataforge.analysis;

import dev.lissandro.dataforge.market.PricePoint;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Calcula o Bull Score (0 a 100) e a fase do ciclo a partir do histórico diário.
 *
 * <pre>
 * Tendência  (35): preço acima da média de 200 dias (20) + média de 50 acima da de 200 (15)
 * Momentum   (25): variação de 90 dias (15) + variação de 30 dias (10), em escala linear
 * RSI 14     (20): 50–70 saudável (20) · 70–80 aquecido (12) · 40–50 neutro (10) · >80 (5) · <40 (0)
 * Máxima     (20): distância da máxima de 1 ano: até 10% (20) · 25% (14) · 50% (7) · mais (0)
 * </pre>
 */
@Component
public class BullScoreCalculator {

    public static final int MIN_HISTORY = 200;
    private static final int CHART_DAYS = 180;
    /** Janela da "máxima do período": 1 ano. */
    private static final int HIGH_WINDOW = 365;

    public CoinAnalysis analyze(String coinId, List<PricePoint> history) {
        if (history.size() < MIN_HISTORY) {
            throw new IllegalArgumentException(coinId + ": precisa de pelo menos " + MIN_HISTORY
                    + " dias de histórico, veio " + history.size());
        }
        List<Double> prices = history.stream().map(PricePoint::price).toList();

        double price = prices.getLast();
        double sma50 = Indicators.sma(prices, 50);
        double sma200 = Indicators.sma(prices, 200);
        double rsi = Indicators.rsi(prices, 14);
        double change30 = Indicators.changePercent(prices, 30);
        double change90 = Indicators.changePercent(prices, 90);
        double drawdown = Indicators.drawdownFromHighPercent(prices.subList(Math.max(0, prices.size() - HIGH_WINDOW), prices.size()));
        double distance200 = (price / sma200 - 1) * 100;
        boolean goldenCross = sma50 > sma200;

        double trend = (price > sma200 ? 20 : 0) + (goldenCross ? 15 : 0);
        double momentum = scale(change90, -20, 60) * 15 + scale(change30, -10, 20) * 10;
        double rsiPoints = rsiPoints(rsi);
        double nearHigh = drawdown <= 10 ? 20 : drawdown <= 25 ? 14 : drawdown <= 50 ? 7 : 0;
        int score = (int) Math.round(trend + momentum + rsiPoints + nearHigh);

        MarketPhase phase = phase(score, rsi, distance200);
        List<String> signals = signals(price, sma200, goldenCross, recentCross(prices), rsi,
                change30, change90, drawdown, distance200);

        return new CoinAnalysis(coinId, history.getLast().date(), price, sma50, sma200, rsi,
                change30, change90, drawdown, distance200, goldenCross, score, phase,
                new CoinAnalysis.ScoreComponents(round1(trend), round1(momentum), rsiPoints, nearHigh),
                signals, prices.subList(Math.max(0, prices.size() - CHART_DAYS), prices.size()));
    }

    /**
     * Score de cada um dos últimos {@code lastDays} dias, usando para cada dia só os preços até ele
     * (sem olhar o futuro). Dias sem 200 dias de histórico antes deles ficam de fora.
     * A distância da máxima usa a janela de 365 dias até o dia, como na análise diária.
     */
    public List<ScorePoint> scoreSeries(String coinId, List<PricePoint> history, int lastDays) {
        List<ScorePoint> series = new ArrayList<>();
        int first = Math.max(MIN_HISTORY, history.size() - lastDays);
        for (int end = first; end <= history.size(); end++) {
            List<PricePoint> window = history.subList(Math.max(0, end - HIGH_WINDOW), end);
            if (window.size() < MIN_HISTORY) continue;
            series.add(ScorePoint.of(analyze(coinId, window)));
        }
        return series;
    }

    static MarketPhase phase(int score, double rsi, double distanceFromSma200) {
        if (rsi > 80 && distanceFromSma200 > 60) return MarketPhase.EUFORIA;
        if (score < 30) return MarketPhase.BEAR;
        if (score < 50) return MarketPhase.ACUMULACAO;
        if (score < 70) return MarketPhase.BULL_INICIAL;
        return MarketPhase.BULL;
    }

    static double rsiPoints(double rsi) {
        if (rsi > 80) return 5;
        if (rsi > 70) return 12;
        if (rsi >= 50) return 20;
        if (rsi >= 40) return 10;
        return 0;
    }

    /** Cruzamento das médias nos últimos 30 dias: +1 cruz dourada, -1 cruz da morte, 0 nenhum. */
    static int recentCross(List<Double> prices) {
        if (prices.size() < 230) return 0;
        boolean aboveNow = Indicators.sma(prices, 50) > Indicators.sma(prices, 200);
        boolean aboveBefore = Indicators.smaDaysAgo(prices, 50, 30) > Indicators.smaDaysAgo(prices, 200, 30);
        if (aboveNow == aboveBefore) return 0;
        return aboveNow ? 1 : -1;
    }

    private static List<String> signals(double price, double sma200, boolean goldenCross, int recentCross,
                                        double rsi, double change30, double change90, double drawdown,
                                        double distance200) {
        List<String> s = new ArrayList<>();
        s.add(price > sma200
                ? fmt("Preço %.1f%% acima da média de 200 dias", distance200)
                : fmt("Preço %.1f%% abaixo da média de 200 dias", -distance200));
        if (recentCross > 0) s.add("Cruz dourada recente: média de 50 dias cruzou acima da de 200");
        else if (recentCross < 0) s.add("Cruz da morte recente: média de 50 dias cruzou abaixo da de 200");
        else s.add(goldenCross ? "Média de 50 dias acima da de 200 (tendência de alta)"
                : "Média de 50 dias abaixo da de 200 (tendência de baixa)");
        if (rsi > 80) s.add(fmt("RSI %.0f: muito sobrecomprado", rsi));
        else if (rsi > 70) s.add(fmt("RSI %.0f: aquecido", rsi));
        else if (rsi < 30) s.add(fmt("RSI %.0f: sobrevendido", rsi));
        else s.add(fmt("RSI %.0f: neutro", rsi));
        s.add(fmt("%+.1f%% em 30 dias, %+.1f%% em 90 dias", change30, change90));
        s.add(drawdown < 1 ? "Na máxima do período"
                : fmt("%.1f%% abaixo da máxima do período", drawdown));
        return s;
    }

    private static double scale(double value, double min, double max) {
        return Math.max(0, Math.min(1, (value - min) / (max - min)));
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    private static String fmt(String pattern, Object... args) {
        return String.format(Locale.forLanguageTag("pt-BR"), pattern, args);
    }
}
