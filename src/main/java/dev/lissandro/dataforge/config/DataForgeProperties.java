package dev.lissandro.dataforge.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * Configuração do Data Forge (prefixo {@code dataforge} no application.yml).
 *
 * @param source      de onde vêm os preços: {@code coingecko} (real) ou {@code demo} (simulado)
 * @param coins       ids das moedas na CoinGecko (ex.: bitcoin, ethereum, solana)
 * @param vsCurrency  moeda de cotação (usd, brl...)
 * @param historyDays quantos dias de histórico buscar (mínimo 200, por causa da média de 200 dias)
 * @param coingecko   ajustes da API da CoinGecko
 */
@Validated
@ConfigurationProperties(prefix = "dataforge")
public record DataForgeProperties(
        @NotBlank String source,
        @NotEmpty List<String> coins,
        @NotBlank String vsCurrency,
        @Min(200) int historyDays,
        CoinGecko coingecko) {

    /**
     * @param baseUrl    endereço da API
     * @param apiKey     chave opcional do plano demo (vai no header x-cg-demo-api-key)
     * @param pauseMillis pausa entre moedas, para respeitar o limite de requisições do plano grátis
     */
    public record CoinGecko(String baseUrl, String apiKey, long pauseMillis) {
    }
}
