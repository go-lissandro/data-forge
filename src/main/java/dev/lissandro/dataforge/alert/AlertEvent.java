package dev.lissandro.dataforge.alert;

/**
 * Algo que aconteceu e vale um aviso.
 *
 * @param text linha já formatada em HTML do Telegram
 */
public record AlertEvent(Type type, String coinId, String text) {

    public enum Type { PHASE_CHANGE, MARKET_PHASE_CHANGE, EXTREME_OVERSOLD, EXTREME_FEAR, GOLDEN_CROSS, DEATH_CROSS }
}
