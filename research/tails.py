"""Retornos futuros medianos e pior queda em 90 dias para condições de extremo e faixas do score."""
import numpy as np, pandas as pd
A = pd.read_pickle('features.pkl')
P = pd.read_csv('prices.csv', index_col=0, parse_dates=True)
# pior queda nos 90 dias seguintes (risco), sem olhar o futuro no sinal
def fwd_min(cid, h=90):
    s = P[cid].dropna()
    m = s[::-1].rolling(h, min_periods=h).min()[::-1].shift(-1)
    return (m / s - 1) * 100
A['fwdmin90'] = pd.concat([fwd_min(c).rename('x').to_frame().assign(coin=c) for c in P.columns]).reset_index().set_index(['index','coin'])['x'].reindex(pd.MultiIndex.from_arrays([A.index, A.coin])).values
core = A.coin.isin(['bitcoin', 'ethereum'])
sets = {'treino': A[core & (A.index <= '2022-12-31')], 'teste≥2023': A[core & (A.index >= '2023-01-01')], 'outras8': A[~core]}

def table(title, conds):
    print(f'\n== {title}')
    print(f"{'condição':38} " + ' | '.join(f'{n:>27}' for n in sets))
    print(f"{'':38} " + ' | '.join(f"{'dias':>5} {'ret90':>6} {'ret180':>6} {'pior90':>6}" for _ in sets))
    for label, fn in conds:
        cells = []
        for n, d in sets.items():
            x = d[fn(d)].dropna(subset=['fwd90'])
            cells.append(f"{len(x):5d} {x.fwd90.median():+6.1f} {x.fwd180.median():+6.1f} {x.fwdmin90.median():+6.1f}" if len(x) else f"{0:5d} {'–':>6} {'–':>6} {'–':>6}")
        print(f'{label:38} ' + ' | '.join(cells))

table('Extremos de "fundo" (medianas)', [
    ('todos os dias', lambda d: d.price > 0),
    ('F&G ≤ 15', lambda d: d.fng <= 15),
    ('F&G ≤ 20 e preço 30%+ abaixo MM200', lambda d: (d.fng <= 20) & (d.dist200 <= -30)),
    ('preço 40%+ abaixo da MM200', lambda d: d.dist200 <= -40),
    ('queda de 60%+ da máxima de 1 ano', lambda d: d.dd365 >= 60),
    ('queda 70%+ da máxima de 1 ano', lambda d: d.dd365 >= 70),
    ('RSI < 25', lambda d: d.rsi < 25),
    ('MM200 caindo 10%+ em 30d', lambda d: d.slope200 <= -10),
])
table('Bull Score por faixa (medianas) — risco x retorno', [
    ('score < 30 (Bear)', lambda d: d.bull < 30),
    ('score 30–49', lambda d: (d.bull >= 30) & (d.bull < 50)),
    ('score 50–69', lambda d: (d.bull >= 50) & (d.bull < 70)),
    ('score ≥ 70', lambda d: d.bull >= 70),
    ('preço abaixo da MM200', lambda d: d.dist200 < 0),
    ('preço acima da MM200', lambda d: d.dist200 >= 0),
])
