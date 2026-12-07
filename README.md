# Data Forge

![CI](https://github.com/go-lissandro/data-forge/actions/workflows/ci.yml/badge.svg)

Termômetro do bull market em Java. Busca o histórico diário de preços de criptomoedas, calcula
indicadores clássicos de ciclo e dá a cada moeda um **Bull Score de 0 a 100** e uma **fase do
mercado**. Guarda o histórico, mostra Fear & Greed e dominância do BTC, e tem um **backtest** que
mede como o score se comportou desde 2018. Avisa no **Telegram** quando algo importante muda.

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
| **Alertas no Telegram** | mudança de fase (moeda ou mercado), cruzamento das médias, zonas de extremo e um resumo diário às 9h |
| **Backtest** (`/backtest.html`) | preço desde 2018 colorido pela fase de cada dia, score e Fear & Greed diários, o que o preço fez depois de cada fase (no período todo e separado em 2018–2022 e 2023+), zonas de extremo com o número de episódios, e a consistência dos sinais entre as 10 moedas |

### Fontes de dados

| Fonte | Para quê | Chave |
|---|---|---|
| Binance (`data-api.binance.vision`) | preços diários, histórico desde 2017 (padrão) | não precisa |
| CoinGecko | dominância do BTC; opcionalmente preços (`DATAFORGE_SOURCE=coingecko`, plano grátis limitado a 365 dias e poucas requisições) | opcional (`COINGECKO_API_KEY`) |
| alternative.me | índice Fear & Greed, histórico desde 2018 | não precisa |

## Bull Score (fórmula v2)

| Critério | Pontos | Como conta |
|---|---|---|
| Tendência | 35 | preço vs. média de 200 dias, rampa de −3% a +7% (20) + média de 50 vs. de 200, rampa de −2% a +4% (15) |
| Momentum | 25 | variação de 90 dias (15, de −20% a +60%) + de 30 dias (10, de −10% a +20%) |
| RSI 14 | 20 | 0 abaixo de 30, sobe até 20 em 50, fica em 20 até 70 e cai até 5 em 85 (sobrecompra) |
| Perto da máxima | 20 | até 10% abaixo da máxima de 1 ano (20) · 25% (14) · 50% (7) · 80% ou mais (0), interpolado |

**Fases:** Bear (< 30) · Acumulação (30–49) · Bull inicial (50–69) · Bull (≥ 70).
Vira **Euforia** quando o RSI passa de 80 e o preço está mais de 60% acima da média de 200 dias.

**Zonas de extremo:** RSI abaixo de 25 (por moeda) e Fear & Greed 15 ou menos (mercado) são
marcados no painel, com link para o que veio depois deles no passado. Não entram no score.

## O que o backtest mostrou

O score **descreve bem a tendência** (marcou Bear em 2018 e 2022, Bull em 2020–21 e 2023–25), mas
**não prevê o retorno**. Testando BTC e ETH até 2022, BTC e ETH de 2023 em diante e as outras 8
moedas separadamente, nenhum indicador nem combinação de pesos apontou na mesma direção nos três
grupos. Na tabela de consistência do app, dias de Bull ganham de um dia qualquer em 4 de 10 moedas,
e dias de Bear em 5 de 10: cara ou coroa.

O único sinal que ficou acima da média nos três grupos foi o RSI abaixo de 25, mas com só ~15
episódios desde 2018, e as moedas caem juntas nos mesmos crashes. Por isso ele aparece como zona
de extremo, com o tamanho da amostra à vista, e não entra no score.

A pesquisa completa, com os números e os scripts para reproduzir, está em
[docs/calibracao.md](docs/calibracao.md).

![Backtest](docs/backtest.png)

## Alertas no Telegram

O bot manda dois tipos de mensagem:

**Na hora**, depois de cada atualização (a cada 6 horas):

| Alerta | Quando |
|---|---|
| Mudança de fase de uma moeda | a fase nova aparece em 2 atualizações seguidas (uma moeda oscilando perto de um limite não gera alertas em sequência) |
| Mudança de fase do mercado | igual, pelo score médio; só conta quando todas as moedas foram analisadas |
| Cruz dourada / cruz da morte | a média de 50 dias cruza a de 200, também confirmado em 2 atualizações |
| Zona de extremo de uma moeda | o RSI cai abaixo de 25; só avisa de novo depois de o RSI voltar acima de 30 |
| Zona de extremo do mercado | o Fear & Greed chega a 15 ou menos; só avisa de novo depois de passar de 25 |

```
🔵 Solana: Bear market → Acumulação · score 35 · RSI 48 · preço -18,0% vs. média de 200 dias
```

**Resumo diário** às 9h (horário de Brasília):

```
☀️ Data Forge · 07/12

🔴 Mercado: Bear market · score médio 6 (-35 em 30 dias)
Fear & Greed 6 (Medo extremo) · dominância do BTC 54,4%

💪 Mais fortes: Chainlink 13 · Bitcoin 7 · Avalanche 7
🥶 Mais fracas: Cardano 3 · Ripple 3 · Sui 4
🟣 Zonas de extremo: Fear & Greed (6)
```

O que já foi avisado fica guardado no banco (tabela `alert_state`), então reiniciar não repete
alertas. Na primeira execução o bot só registra a situação atual, sem avisar. Se o envio falhar,
os mesmos alertas são tentados de novo na atualização seguinte.

### Como configurar

1. No Telegram, abra o **@BotFather**, mande `/newbot` e siga os passos. Ele devolve o **token**
   do bot (algo como `123456789:AAH...`). Guarde como segredo: quem tem o token controla o bot.
2. Abra uma conversa com o seu bot novo e mande qualquer mensagem (o bot só pode escrever para
   quem já falou com ele).
3. Descubra o seu **chat id**: abra `https://api.telegram.org/bot<TOKEN>/getUpdates` no navegador
   e procure `"chat":{"id":...}`. Para um grupo, adicione o bot ao grupo, mande uma mensagem lá
   e faça o mesmo (o id de grupo começa com `-`).
4. Defina as variáveis e reinicie o Data Forge:

   ```bash
   TELEGRAM_BOT_TOKEN=123456789:AAH... TELEGRAM_CHAT_ID=987654321 mvn spring-boot:run
   ```

   No `docker compose`, coloque `TELEGRAM_BOT_TOKEN` e `TELEGRAM_CHAT_ID` no arquivo `.env`.
5. Teste: `curl -X POST http://localhost:8080/api/alerts/test`. A mensagem "Data Forge
   conectado" deve chegar.

Opcional: `DATAFORGE_PUBLIC_URL` (o endereço onde o painel está publicado) adiciona um link
"Abrir painel" em cada mensagem.

## API

| Método | Caminho | O que faz |
|---|---|---|
| GET | `/api/overview` | score médio, fase, variação em 30 dias, Fear & Greed, dominância, falhas |
| GET | `/api/overview/history?days=365` | score médio do mercado por dia |
| GET | `/api/coins` | análise de todas as moedas, da mais forte para a mais fraca |
| GET | `/api/coins/{id}` | uma moeda (ex.: `bitcoin`) |
| GET | `/api/coins/{id}/history?days=365` | score guardado da moeda por dia |
| GET | `/api/cycle/history?days=365` | Fear & Greed e dominância por dia |
| GET | `/api/backtest/{id}` | score de cada dia desde 2018, estatísticas por fase e por período, zonas de extremo |
| GET | `/api/backtest/consistency` | retorno a mais de cada sinal em cada moeda, comparado a um dia qualquer |
| POST | `/api/refresh` | atualiza agora |
| GET | `/api/alerts` | se os alertas no Telegram estão configurados |
| POST | `/api/alerts/test` | manda uma mensagem de teste (no máximo uma por minuto) |
| GET | `/actuator/health` | saúde da aplicação (para o deploy) |

Os dados se atualizam sozinhos a cada 6 horas.

## Configuração

Em `src/main/resources/application.yml`, ou por variável de ambiente:

| Variável | Padrão | O que faz |
|---|---|---|
| `DATAFORGE_SOURCE` | `binance` | `binance`, `coingecko` ou `demo` |
| `DATAFORGE_CYCLE` | `true` | busca Fear & Greed e dominância |
| `COINGECKO_API_KEY` | vazio | chave grátis do plano Demo da CoinGecko |
| `TELEGRAM_BOT_TOKEN` | vazio | token do bot; sem ele, alertas desligados |
| `TELEGRAM_CHAT_ID` | vazio | para quem o bot manda as mensagens |
| `DATAFORGE_PUBLIC_URL` | vazio | endereço do painel, para o link nas mensagens |
| `SPRING_DATASOURCE_URL` | H2 em `./data` | ex.: `jdbc:postgresql://host:5432/dataforge` |
| `SPRING_DATASOURCE_USERNAME` / `_PASSWORD` | `sa` / vazio | credenciais do banco |
| `PORT` | `8080` | porta HTTP (Render e Railway definem sozinhos) |

As moedas ficam em `dataforge.coins` no `application.yml` (id da CoinGecko + par na Binance).

## Deploy

A imagem Docker roda em qualquer lugar que aceite container. Três caminhos:

- **VPS (recomendado para rodar 24h):** copie o projeto e rode `docker compose up -d`. Defina
  `POSTGRES_PASSWORD` num arquivo `.env` ao lado do `docker-compose.yml`.
- **Google Cloud grátis (e2-micro):** no Cloud Shell, rode
  `bash <(curl -fsSL https://raw.githubusercontent.com/go-lissandro/data-forge/main/deploy/gcp.sh)`.
  O script cria a VM dentro do Free Tier (e2-micro, us-east1, disco pd-standard de 30 GB), com
  swap, Docker e o Data Forge com H2. O painel fica fechado e é acessado por túnel SSH, a menos
  que você rode com `OPEN_PANEL=1`. Os comandos para configurar o Telegram aparecem no fim.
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
├── alert/      alertas e resumo diário no Telegram
├── service/    atualização agendada e visão geral
└── web/        API REST
src/main/resources/static/   painéis (Hoje e Backtest)
research/                     scripts em Python da pesquisa de calibração
docs/calibracao.md            resultado da pesquisa
```

## Próximos passos

- Comandos no bot do Telegram (ex.: `/score bitcoin`), se fizer falta
- Refazer a pesquisa de calibração quando houver mais um ciclo completo de dados
