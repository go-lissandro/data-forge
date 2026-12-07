package dev.lissandro.dataforge.alert;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuração dos alertas no Telegram (prefixo {@code dataforge.telegram}).
 * Sem token ou chat id, os alertas ficam desligados.
 *
 * @param botToken  token do bot, dado pelo @BotFather (variável TELEGRAM_BOT_TOKEN)
 * @param chatId    para quem mandar: seu id, ou o de um grupo/canal (variável TELEGRAM_CHAT_ID)
 * @param publicUrl endereço do painel, para o link "Abrir painel" nas mensagens (opcional)
 */
@ConfigurationProperties(prefix = "dataforge.telegram")
public record TelegramProperties(String baseUrl, String botToken, String chatId, String publicUrl) {

    public boolean enabled() {
        return botToken != null && !botToken.isBlank() && chatId != null && !chatId.isBlank();
    }

    public String apiBaseUrl() {
        return baseUrl == null || baseUrl.isBlank() ? "https://api.telegram.org" : baseUrl;
    }
}
