package dev.lissandro.dataforge.analysis;

import java.util.List;

/** Indicadores técnicos sobre uma série de preços (do mais antigo para o mais recente). */
public final class Indicators {

    private Indicators() {
    }

    /** Média simples dos últimos {@code period} preços. */
    public static double sma(List<Double> prices, int period) {
        requireSize(prices, period);
        double sum = 0;
        for (int i = prices.size() - period; i < prices.size(); i++) {
            sum += prices.get(i);
        }
        return sum / period;
    }

    /** Média simples terminando {@code daysAgo} dias antes do último preço. */
    public static double smaDaysAgo(List<Double> prices, int period, int daysAgo) {
        return sma(prices.subList(0, prices.size() - daysAgo), period);
    }

    /**
     * RSI de Wilder. Acima de 70 costuma indicar sobrecompra; abaixo de 30, sobrevenda.
     */
    public static double rsi(List<Double> prices, int period) {
        requireSize(prices, period + 1);
        double gain = 0;
        double loss = 0;
        for (int i = 1; i <= period; i++) {
            double change = prices.get(i) - prices.get(i - 1);
            if (change > 0) gain += change; else loss -= change;
        }
        double avgGain = gain / period;
        double avgLoss = loss / period;
        for (int i = period + 1; i < prices.size(); i++) {
            double change = prices.get(i) - prices.get(i - 1);
            avgGain = (avgGain * (period - 1) + Math.max(change, 0)) / period;
            avgLoss = (avgLoss * (period - 1) + Math.max(-change, 0)) / period;
        }
        if (avgLoss == 0) {
            return avgGain == 0 ? 50 : 100;
        }
        double rs = avgGain / avgLoss;
        return 100 - 100 / (1 + rs);
    }

    /** Variação percentual entre o preço de {@code days} dias atrás e o último. */
    public static double changePercent(List<Double> prices, int days) {
        requireSize(prices, days + 1);
        double last = prices.getLast();
        double past = prices.get(prices.size() - 1 - days);
        return (last / past - 1) * 100;
    }

    /** Quanto o último preço está abaixo da máxima da série, em % (0 = está na máxima). */
    public static double drawdownFromHighPercent(List<Double> prices) {
        requireSize(prices, 1);
        double high = prices.stream().mapToDouble(Double::doubleValue).max().orElseThrow();
        return (1 - prices.getLast() / high) * 100;
    }

    private static void requireSize(List<Double> prices, int min) {
        if (prices.size() < min) {
            throw new IllegalArgumentException(
                    "Histórico insuficiente: " + prices.size() + " preços, precisa de " + min);
        }
    }
}
