# Data Forge

![CI](https://github.com/go-lissandro/data-forge/actions/workflows/ci.yml/badge.svg)

Termômetro do bull market em Java. Busca o histórico diário de preços de criptomoedas, calcula
indicadores clássicos de ciclo e dá a cada moeda um **Bull Score de 0 a 100** e uma **fase do
mercado**. Guarda o histórico, mostra Fear & Greed e dominância do BTC, e tem um **backtest** que
mede como o score se comportou desde 2018.

![Painel](docs/painel.png)

> Indicador técnico para estudo. Não é recomendação de investimento.

## Como rodar

Precisa de Java 21 e Maven.

```bash
mvn spring-boot:run
```

Abra http://localhost:8080. Na primeira vez, ele busca 600 dias de preço de cada moeda na Binance
e preenche 1 ano de histórico de scores. Isso leva uns 15 segundos.

Com Docker (aplicação + Postgres):

```bash
docker compose up -d
```

Sem internet, com dados simulados:

```bash
DATAFORGE_SOURCE=demo DATAFORGE_CYCLE=false mvn spring-boot:run
```

## O que tem

| Página / recurso | O que mostra |
|---|---|
| **Hoje** (`/`) | score médio e fase do mercado, evolução do score médio em 1 ano, Fear & Greed, dominância do BTC, e um cartão por moeda com score, fase, desde quando está nela e variação em 30 dias |
| **Backtest** (`/backtest.html`) | preço desde 2018 colorido pela fase de cada dia, score diário, Fear & Greed diário e o que o preço fez nos 30/90/180 dias seguintes a cada fase |

### Fontes de dados

| Fonte | Para quê | Chave |
|---|---|---|
| Binance (`data-api.binance.vision`) | preços diários, histórico desde 2017 (padrão) | não precisa |
| CoinGecko | dominância do BTC; opcionalmente preços (`DATAFORGE_SOURCE=coingecko`, plano grátis limitado a 365 dias e poucas requisições) | opcional (`COINGECKO_API_KEY`) |
| alternative.me | índice Fear & Greed, histórico desde 2018 | não precisa |

## Bull Score

| Critério | Pontos | Como conta |
|---|---|---|
| Tendência | 35 | preço acima da média de 200 dias (20) + média de 50 acima da de 200 (15) |
| Momentum | 25 | variação de 90 dias (15, de -20% a +60%) + de 30 dias (10, de -10% a +20%) |
| RSI 14 | 20 | 50–70 saudável (20) · 70–80 aquecido (12) · 40–50 (10) · acima de 80 (5) · abaixo de 40 (0) |
| Perto da máxima | 20 | até 10% abaixo da máxima de 1 ano (20) · até 25% (14) · até 50% (7) · mais (0) |

**Fases:** Bear (< 30) · Acumulação (30–49) · Bull inicial (50–69) · Bull (≥ 70).
Vira **Euforia** quando o RSI passa de 80 e o preço está mais de 60% acima da média de 200 dias.

## O que o backtest mostrou

Bitcoin, março de 2018 a dezembro de 2026 (3.200 dias), retorno médio nos 90 dias seguintes:

| Fase | % do tempo | Retorno em 90 dias | Subiu em 90 dias |
|---|---|---|---|
| Bear | 34% | +6,4% | 48% |
| Acumulação | 15% | +15,7% | 55% |
| Bull inicial | 13% | +16,6% | 63% |
| Bull | 37% | +18,3% | 56% |
| Euforia | 1% | +61,1% | 83% |
| **Qualquer dia** | 100% | **+14,0%** | 54% |

Leitura honesta: o score **descreve bem a tendência** (marcou Bear em 2018 e 2022, Bull em 2020–21
e 2023–25), mas **prevê pouco**. Depois de dias em Bull o retorno foi só um pouco acima da média,
e os melhores pontos de compra (fundos de dez/2018 e nov/2022) tinham score 0. É o atraso típico
de indicadores de tendência. "Euforia" teve poucos dias (30), cedo demais para concluir algo.

## API

| Método | Caminho | O que faz |
|---|---|---|
| GET | `/api/overview` | score médio, fase, variação em 30 dias, Fear & Greed, dominância, falhas |
| GET | `/api/overview/history?days=365` | score médio do mercado por dia |
| GET | `/api/coins` | análise de todas as moedas, da mais forte para a mais fraca |
| GET | `/api/coins/{id}` | uma moeda (ex.: `bitcoin`) |
| GET | `/api/coins/{id}/history?days=365` | score guardado da moeda por dia |
| GET | `/api/cycle/history?days=365` | Fear & Greed e dominância por dia |
| GET | `/api/backtest/{id}` | score de cada dia desde 2018 e estatísticas por fase |
| POST | `/api/refresh` | atualiza agora |
| GET | `/actuator/health` | saúde da aplicação (para o deploy) |

Os dados se atualizam sozinhos a cada 6 horas.

## Configuração

Em `src/main/resources/application.yml`, ou por variável de ambiente:

| Variável | Padrão | O que faz |
|---|---|---|
| `DATAFORGE_SOURCE` | `binance` | `binance`, `coingecko` ou `demo` |
| `DATAFORGE_CYCLE` | `true` | busca Fear & Greed e dominância |
| `COINGECKO_API_KEY` | vazio | chave grátis do plano Demo da CoinGecko |
| `SPRING_DATASOURCE_URL` | H2 em `./data` | ex.: `jdbc:postgresql://host:5432/dataforge` |
| `SPRING_DATASOURCE_USERNAME` / `_PASSWORD` | `sa` / vazio | credenciais do banco |
| `PORT` | `8080` | porta HTTP (Render e Railway definem sozinhos) |

As moedas ficam em `dataforge.coins` no `application.yml` (id da CoinGecko + par na Binance).

## Deploy

A imagem Docker roda em qualquer lugar que aceite container. Três caminhos:

- **VPS (recomendado para rodar 24h):** copie o projeto e rode `docker compose up -d`. Defina
  `POSTGRES_PASSWORD` num arquivo `.env` ao lado do `docker-compose.yml`.
- **Render / Railway:** crie um serviço a partir deste repositório (eles usam o `Dockerfile`) e
  um Postgres gerenciado; passe `SPRING_DATASOURCE_URL`, `_USERNAME` e `_PASSWORD`. No plano
  grátis do Render o serviço dorme sem acesso, então as atualizações automáticas param.
- **Só a imagem:** `docker build -t data-forge .` e
  `docker run -p 8080:8080 -v dataforge-data:/app/data data-forge` (usa H2 no volume).

O GitHub Actions roda os testes e o build da imagem a cada push (`.github/workflows/ci.yml`).

## Estrutura

```
src/main/java/dev/lissandro/dataforge/
├── market/     fontes de preço (Binance, CoinGecko, demo)
├── analysis/   indicadores, Bull Score e fases
├── history/    histórico dos scores no banco
├── cycle/      Fear & Greed e dominância do BTC
├── backtest/   score dia a dia desde 2018 e estatísticas por fase
├── service/    atualização agendada e visão geral
└── web/        API REST
src/main/resources/static/   painéis (Hoje e Backtest)
```

## Próximos passos

- Alertas no Telegram quando uma moeda muda de fase (a planejar)
- Calibrar o score com o backtest: hoje ele zera em bear profundo e perde resolução nos fundos
