"""Baixa da Binance o histórico diário das 10 moedas e o Fear & Greed (alternative.me) para prices.csv e fng.csv."""
import json, urllib.request, time, pandas as pd
COINS = {'bitcoin':'BTCUSDT','ethereum':'ETHUSDT','solana':'SOLUSDT','binancecoin':'BNBUSDT','ripple':'XRPUSDT',
         'cardano':'ADAUSDT','avalanche-2':'AVAXUSDT','chainlink':'LINKUSDT','dogecoin':'DOGEUSDT','sui':'SUIUSDT'}
def get(url):
    with urllib.request.urlopen(url, timeout=30) as r: return json.load(r)
frames = {}
for cid, sym in COINS.items():
    rows, start = [], 1500000000000
    while True:
        page = get(f'https://data-api.binance.vision/api/v3/klines?symbol={sym}&interval=1d&limit=1000&startTime={start}')
        if not page: break
        rows += page
        if len(page) < 1000: break
        start = page[-1][0] + 86400000
    s = pd.Series([float(r[4]) for r in rows], index=pd.to_datetime([r[0] for r in rows], unit='ms').normalize(), name=cid)
    frames[cid] = s[~s.index.duplicated()]
    print(cid, len(s), s.index[0].date(), s.index[-1].date())
pd.DataFrame(frames).to_csv('prices.csv')
fg = get('https://api.alternative.me/fng/?limit=0')['data']
pd.Series({pd.to_datetime(int(d['timestamp']), unit='s').normalize(): int(d['value']) for d in fg}, name='fng').sort_index().to_csv('fng.csv')
print('fng', len(fg))
