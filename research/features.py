"""Calcula, para cada moeda e dia, os indicadores (só com o passado) e os retornos futuros. Gera features.pkl."""
import numpy as np, pandas as pd
P = pd.read_csv('prices.csv', index_col=0, parse_dates=True)
FNG = pd.read_csv('fng.csv', index_col=0, parse_dates=True).iloc[:, 0]

def rsi(s, n=14):
    d = s.diff(); g = d.clip(lower=0); l = -d.clip(upper=0)
    ag = g.ewm(alpha=1/n, adjust=False).mean(); al = l.ewm(alpha=1/n, adjust=False).mean()
    return 100 - 100 / (1 + ag / al)

def features(cid):
    s = P[cid].dropna()
    f = pd.DataFrame({'price': s})
    f['coin'] = cid
    f['sma50'] = s.rolling(50).mean(); f['sma200'] = s.rolling(200).mean()
    f['dist200'] = (s / f.sma200 - 1) * 100
    f['dd365'] = (1 - s / s.rolling(365, min_periods=200).max()) * 100
    f['up_from_low'] = (s / s.rolling(365, min_periods=200).min() - 1) * 100
    f['rsi'] = rsi(s)
    f['ret30'] = s.pct_change(30) * 100; f['ret90'] = s.pct_change(90) * 100
    f['slope200'] = f.sma200.pct_change(30) * 100
    f['golden'] = (f.sma50 > f.sma200).astype(int)
    f['vol30'] = np.log(s).diff().rolling(30).std() * np.sqrt(365) * 100
    f['fng'] = FNG.reindex(f.index)
    f['fng30'] = FNG.rolling(30, min_periods=20).mean().reindex(f.index)
    for h in (30, 90, 180):
        f[f'fwd{h}'] = (s.shift(-h) / s - 1) * 100
    # Bull Score atual (mesma fórmula do Java)
    clip = lambda x: x.clip(0, 1)
    trend = np.where(s > f.sma200, 20, 0) + np.where(f.golden == 1, 15, 0)
    mom = clip((f.ret90 + 20) / 80) * 15 + clip((f.ret30 + 10) / 30) * 10
    r = f.rsi
    rsip = np.select([r > 80, r > 70, r >= 50, r >= 40], [5, 12, 20, 10], 0)
    nh = np.select([f.dd365 <= 10, f.dd365 <= 25, f.dd365 <= 50], [20, 14, 7], 0)
    f['bull'] = trend + mom + rsip + nh
    return f.iloc[199:]

ALL = pd.concat([features(c) for c in P.columns])
ALL.to_pickle('features.pkl')
