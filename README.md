# Data Forge

Termômetro do bull market em Java. Busca o histórico diário de preços de criptomoedas, calcula
indicadores clássicos de ciclo e dá a cada moeda um **Bull Score de 0 a 100** e uma **fase do
mercado**. Mostra o resultado num painel web e numa API REST.

![Painel no modo demo](docs/painel-demo.png)

> Indicador técnico para estudo. Não é recomendação de investimento.

## Como rodar

Precisa de Java 21 e Maven.

```bash
# dados reais da CoinGecko (precisa de internet)
mvn spring-boot:run

# dados simulados, sem internet
DATAFORGE_SOURCE=demo mvn spring-boot:run
```

Depois abra http://localhost:8080.

Na primeira subida com a CoinGecko, a análise leva uns 25 segundos, porque o plano grátis aceita
poucas requisições por minuto e há uma pausa entre as moedas. Se precisar de limites maiores,
crie uma chave grátis do plano Demo em coingecko.com/api e rode com `COINGECKO_API_KEY=sua-chave`.

## Bull Score

| Critério | Pontos | Como conta |
|---|---|---|
| Tendência | 35 | preço acima da média de 200 dias (20) + média de 50 acima da de 200 (15) |
| Momentum | 25 | variação de 90 dias (15, de -20% a +60%) + de 30 dias (10, de -10% a +20%) |
| RSI 14 | 20 | 50–70 saudável (20) · 70–80 aquecido (12) · 40–50 (10) · acima de 80 (5) · abaixo de 40 (0) |
| Perto da máxima | 20 | até 10% abaixo da máxima de 1 ano (20) · até 25% (14) · até 50% (7) · mais (0) |

**Fases:** Bear (< 30) · Acumulação (30–49) · Bull inicial (50–69) · Bull (≥ 70).
Vira **Euforia** quando o RSI passa de 80 e o preço está mais de 60% acima da média de 200 dias.
A fase do mercado usa a média dos scores (e vira Euforia se metade das moedas estiver em euforia).

## API

| Método | Caminho | O que faz |
|---|---|---|
| GET | `/api/overview` | score médio, fase do mercado, quantas moedas em cada fase, falhas |
| GET | `/api/coins` | análise de todas as moedas, da mais forte para a mais fraca |
| GET | `/api/coins/{id}` | uma moeda (id da CoinGecko, ex.: `bitcoin`) |
| POST | `/api/refresh` | atualiza agora |

Os dados se atualizam sozinhos a cada 6 horas.

## Configuração

Em `src/main/resources/application.yml`:

- `dataforge.coins`: lista de moedas (ids da CoinGecko)
- `dataforge.vs-currency`: moeda de cotação (`usd`, `brl`...)
- `dataforge.refresh-cron`: frequência da atualização automática
- `dataforge.source`: `coingecko` ou `demo` (ou a variável `DATAFORGE_SOURCE`)

## Estrutura

```
src/main/java/dev/lissandro/dataforge/
├── market/     fontes de preço (CoinGecko e demo)
├── analysis/   indicadores, Bull Score e fases
├── service/    atualização agendada e resultado em memória
└── web/        API REST
src/main/resources/static/index.html   painel
```

## Próximos passos possíveis

- Guardar o histórico dos scores num banco (Postgres/H2) para ver a evolução do ciclo
- Alertas no Telegram quando uma moeda muda de fase
- Indicadores de ciclo do Bitcoin: dominância, MVRV, Fear & Greed
- Backtest: como o score se comportou nos ciclos de 2017, 2021 e 2024
