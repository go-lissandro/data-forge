package dev.lissandro.dataforge.config;

import dev.lissandro.dataforge.market.Coin;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * Configuração do Data Forge (prefixo {@code dataforge} no application.yml).
 *
 * @param source       de onde vêm os preços: {@code binance} (padrão), {@code coingecko} ou {@code demo}
 * @param coins        moedas acompanhadas (id da CoinGecko + par na Binance)
 * @param vsCurrency   moeda de cotação da CoinGecko (a Binance usa o par, ex.: USDT)
 * @param historyDays  dias de histórico buscados a cada atualização (mínimo 200, por causa da média de 200 dias)
 * @param backfillDays ao ver uma moeda pela primeira vez, quantos dias de score passado calcular e guardar
 * @param cycleEnabled busca dominância do BTC e Fear &amp; Greed (desligue em testes ou sem internet)
 */
@Validated
@ConfigurationProperties(prefix = "dataforge")
public record DataForgeProperties(
        @NotBlank String source,
        @NotEmpty List<@Valid Coin> coins,
        @NotBlank String vsCurrency,
        @Min(200) int historyDays,
        @Min(0) int backfillDays,
        boolean cycleEnabled,
        Binance binance,
        CoinGecko coingecko,
        FearGreed fearGreed) {

    public record Binance(String baseUrl) {
    }

    /**
     * @param apiKey      chave opcional do plano Demo (header x-cg-demo-api-key)
     * @param pauseMillis pausa entre moedas quando a CoinGecko é a fonte de preços
     */
    public record CoinGecko(String baseUrl, String apiKey, long pauseMillis) {
    }

    public record FearGreed(String baseUrl) {
    }
}
