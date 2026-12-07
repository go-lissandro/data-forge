package dev.lissandro.dataforge.alert;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Envia mensagens pela API de bots do Telegram (sendMessage, formato HTML). */
@Component
public class TelegramClient {

    /** Limite do Telegram é 4096 caracteres; sobra margem. */
    static final int MAX_LENGTH = 4000;

    private final TelegramProperties properties;
    private final RestClient http;

    public TelegramClient(TelegramProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        this.http = builder.baseUrl(properties.apiBaseUrl()).build();
    }

    public boolean enabled() {
        return properties.enabled();
    }

    /** Envia o texto, quebrando em várias mensagens se passar do limite. */
    public void send(String html) {
        if (!enabled()) throw new IllegalStateException("Telegram não configurado");
        for (String part : split(html)) {
            try {
                http.post()
                        .uri("/bot" + properties.botToken() + "/sendMessage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("chat_id", properties.chatId(), "text", part,
                                "parse_mode", "HTML", "disable_web_page_preview", true))
                        .retrieve()
                        .toBodilessEntity();
            } catch (RestClientException e) {
                // a mensagem de erro pode trazer a URL, que contém o token
                throw new TelegramException(hideToken(e.getMessage()));
            }
        }
    }

    String hideToken(String message) {
        return message == null ? "erro desconhecido" : message.replace(properties.botToken(), "***");
    }

    /** Quebra nas linhas, para não cortar uma tag HTML no meio. */
    static List<String> split(String text) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : text.split("\n", -1)) {
            if (!current.isEmpty() && current.length() + line.length() + 1 > MAX_LENGTH) {
                parts.add(current.toString());
                current.setLength(0);
            }
            if (!current.isEmpty()) current.append('\n');
            current.append(line.length() > MAX_LENGTH ? line.substring(0, MAX_LENGTH) : line);
        }
        if (!current.isEmpty()) parts.add(current.toString());
        return parts;
    }

    public static class TelegramException extends RuntimeException {
        public TelegramException(String message) {
            super(message);
        }
    }
}
