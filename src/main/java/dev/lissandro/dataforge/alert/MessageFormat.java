package dev.lissandro.dataforge.alert;

import dev.lissandro.dataforge.analysis.MarketPhase;

import java.util.Locale;

/** Formatação das mensagens do Telegram (HTML). */
final class MessageFormat {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

    private MessageFormat() {
    }

    static String fmt(String pattern, Object... args) {
        return String.format(PT_BR, pattern, args);
    }

    static String coinName(String id) {
        String name = id.replaceAll("-\\d+$", "").replace('-', ' ');
        return escape(Character.toUpperCase(name.charAt(0)) + name.substring(1));
    }

    static String label(String phase) {
        return escape(MarketPhase.valueOf(phase).getLabel());
    }

    static String icon(MarketPhase phase) {
        return switch (phase) {
            case BEAR -> "🔴";
            case ACUMULACAO -> "🟠";
            case BULL_INICIAL -> "🔵";
            case BULL -> "🟢";
            case EUFORIA -> "🟣";
        };
    }

    /** Escapa texto para o modo HTML do Telegram. */
    static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
