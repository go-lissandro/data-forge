"""Compara a fórmula v1 (degraus) com a v2 (rampas) do Bull Score. Rode depois de fetch.py e features.py."""
import numpy as np, pandas as pd

A = pd.read_pickle('features.pkl')
sc = lambda x, lo, hi: ((x - lo) / (hi - lo)).clip(0, 1)
gap = (A.sma50 / A.sma200 - 1) * 100
r = A.rsi

trend = sc(A.dist200, -3, 7) * 20 + sc(gap, -2, 4) * 15
mom = sc(A.ret90, -20, 60) * 15 + sc(A.ret30, -10, 20) * 10
rsip = np.where(r < 50, sc(r, 30, 50) * 10 + np.where(r >= 45, sc(r, 45, 50) * 10, 0),
                np.where(r <= 70, 20, 20 - sc(r, 70, 85) * 15))
nh = np.interp(A.dd365, [0, 10, 25, 50, 80], [20, 20, 14, 7, 0])
A['v2'] = (trend + mom + rsip + nh).round()

phase = lambda s: pd.cut(s, [-1, 29.5, 49.5, 69.5, 101], labels=['Bear', 'Acumulação', 'Bull inicial', 'Bull'])
p1, p2 = phase(A.bull), phase(A.v2)
print(pd.DataFrame({'v1': p1.value_counts(normalize=True), 'v2': p2.value_counts(normalize=True)}).round(3))
print('fases iguais:', round((p1 == p2).mean(), 3), '| correlação:', round(A.bull.corr(A.v2), 3))
print('dias com score 0: v1', round((A.bull == 0).mean(), 3), '| v2', round((A.v2 == 0).mean(), 3))
