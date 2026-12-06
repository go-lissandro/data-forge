# Calibração do Bull Score com o backtest

Pesquisa feita em 06/12/2026 com dados diários da Binance (10 moedas, desde 2017) e o índice
Fear & Greed (desde 2018). Os scripts estão em [`research/`](../research) e reproduzem todos os
números abaixo:

```bash
cd research
python3 fetch.py && python3 features.py
python3 corr.py      # correlações
python3 tails.py     # zonas de extremo e faixas do score
python3 ramps.py     # fórmula v1 x v2
```

## Pergunta

Dá para ajustar os pesos do Bull Score para ele **prever** o retorno dos meses seguintes, em
especial para marcar fundos?

## Como foi testado

Cada indicador foi calculado só com dados até o dia. O retorno usado é o dos 90 e 180 dias
seguintes. Para não "decorar" o passado, os dados foram separados em três grupos:

| Grupo | Uso |
|---|---|
| BTC e ETH, 2018–2022 | treino: onde um ajuste seria feito |
| BTC e ETH, 2023 em diante | teste: período que o ajuste não viu |
| As outras 8 moedas, período todo | teste: moedas que o ajuste não viu |

Um sinal só foi considerado útil se apontasse na mesma direção nos três grupos.

## Resultado 1: nenhum indicador prevê o retorno de forma estável

Correlação de ranking com o retorno dos 90 dias seguintes (+ = valor alto antecede alta):

| Indicador | Treino | Teste ≥ 2023 | Outras 8 moedas |
|---|---|---|---|
| Bull Score (v1) | +0,22 | −0,19 | −0,02 |
| Distância da média de 200 dias | +0,17 | −0,19 | −0,01 |
| Queda desde a máxima de 1 ano | −0,13 | +0,12 | −0,04 |
| RSI 14 | +0,16 | −0,01 | +0,01 |
| Variação em 90 dias | +0,18 | −0,11 | −0,01 |
| Fear & Greed | +0,18 | −0,04 | +0,04 |

Os sinais se invertem entre o treino e os testes. Qualquer peso ajustado no treino teria piorado
o resultado fora dele.

## Resultado 2: os sinais de "fundo" também não se sustentam

Mediana do retorno nos 180 dias seguintes:

| Condição | Treino | Teste ≥ 2023 | Outras 8 |
|---|---|---|---|
| Todos os dias (referência) | +9,4% | +12,0% | −0,2% |
| F&G ≤ 20 e preço 30%+ abaixo da média de 200 | −13,6% | +15,8% | −7,5% |
| Preço 40%+ abaixo da média de 200 | −10,2% | +25,9% | −12,8% |
| Queda de 60%+ desde a máxima de 1 ano | +10,7% | +62,5% | −10,0% |

## Resultado 3: o score alto também não protege de quedas

Mediana da pior queda nos 90 dias seguintes, nas outras 8 moedas: −23% com score ≥ 70 e −19% em
Bear. Ou seja, o score não serve nem como filtro de risco.

## Resultado 4: um sinal apontou na mesma direção, mas a amostra é pequena

Mediana do retorno nos 90 dias seguintes, comparada à referência (todos os dias) de cada grupo:

| Condição | Treino | Teste ≥ 2023 | Outras 8 |
|---|---|---|---|
| Referência | +2,0% | +5,6% | −2,3% |
| RSI abaixo de 25 | +5,7% | +28,2% | +13,0% |
| Fear & Greed ≤ 15 | +10,2% | +3,3% | +0,2% |

- **RSI < 25** ficou acima da referência nos três grupos. É o único.
- **Fear & Greed ≤ 15** falhou no teste de 2023 em diante. O que ele teve de consistente foi uma
  queda menor nos 90 dias seguintes (pior queda mediana de −13%, −10% e −15%, contra −19%, −12% e
  −21% da referência), não um retorno maior.

Mesmo o RSI < 25 merece cautela:

- são poucos episódios: no Bitcoin, 15 em quase 9 anos;
- as moedas caem juntas nos mesmos crashes, então "funcionou em 8 de 8 moedas" significa os
  mesmos ~15 episódios vistos 8 vezes, não 8 confirmações independentes;
- no próprio Bitcoin, sozinho, ele rendeu 2,6 pontos a menos que a referência em 2018–2022 e
  22,4 a mais de 2023 em diante.

Por isso os dois aparecem no app como **zonas de extremo**, com as estatísticas e o tamanho da
amostra à vista, e nenhum entra no score.

## Por quê

De 2018 a 2026 o cripto teve só 2 a 3 ciclos completos. Com tão poucos episódios
independentes, qualquer regra ajustada ao passado acaba descrevendo aqueles episódios
específicos. O backtest ficaria bonito e seria enganoso.

## O que mudou no app (v0.3)

1. **Pesos mantidos.** O Bull Score continua sendo um termômetro de tendência, não uma previsão.
2. **Fórmula v2, contínua.** Na v1, 7,5% dos dias tinham score exatamente 0 e, em dezembro de
   2026, 9 das 10 moedas estavam em 0. A v2 troca os degraus por rampas escolhidas para
   acompanhar a v1, não para melhorar retorno:

   | | v1 | v2 |
   |---|---|---|
   | Dias em Bear | 42% | 37% |
   | Dias em Acumulação | 13% | 18% |
   | Dias em Bull inicial | 16% | 14% |
   | Dias em Bull | 28% | 31% |
   | Dias com score 0 | 7,5% | 0,9% |

   As fases são iguais em 87% dos dias e a correlação entre as versões é 0,99. O histórico
   gravado com a v1 é recalculado sozinho na primeira execução.
3. **Zonas de extremo** (RSI < 25 por moeda, F&G ≤ 15 no mercado) marcadas no painel, com link
   para o histórico delas.
4. **Backtest com validação:** medianas no lugar de médias, as mesmas estatísticas separadas em
   2018–2022 e 2023 em diante, as zonas de extremo com o número de episódios, e uma tabela de
   consistência entre as 10 moedas.

## Para revisitar

Quando houver mais um ciclo completo de dados (ou dados anteriores a 2017 de outra fonte), vale
rodar a pesquisa de novo. Se algum sinal passar a apontar na mesma direção nos três grupos, com
mais episódios, aí sim faz sentido colocá-lo no score.
