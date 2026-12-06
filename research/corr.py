"""Correlação de ranking entre cada indicador e o retorno futuro, no treino e nos dois conjuntos de teste."""
import pandas as pd
A = pd.read_pickle('features.pkl')
core = A.coin.isin(['bitcoin', 'ethereum'])
sets = {
    'treino BTC+ETH ≤2022': A[core & (A.index <= '2022-12-31')],
    'teste BTC+ETH ≥2023': A[core & (A.index >= '2023-01-01')],
    'teste outras 8 moedas': A[~core],
}
feats = ['bull', 'dist200', 'dd365', 'up_from_low', 'rsi', 'ret30', 'ret90', 'slope200', 'vol30', 'fng', 'fng30']
for tgt in ('fwd90', 'fwd180'):
    print(f'\nCorrelação de Spearman com o retorno futuro {tgt}  (+ = valor alto antecede alta)')
    rows = {}
    for name, d in sets.items():
        d = d.dropna(subset=[tgt])
        rows[name] = {f: d[f].rank().corr(d[tgt].rank()) for f in feats}
    print(pd.DataFrame(rows).round(3).to_string())
