"""
RICERCA SUI MINUTI — operare sul brevissimo periodo (candele da 5 e 15 minuti) dà un vantaggio?

Domanda: sui mercati con lo spread più basso (Nasdaq 100, S&P 500, DAX, oro, euro/dollaro, più il Bitcoin
come confronto) esiste una regola da pochi minuti che guadagna DOPO i costi veri di Capital.com?

  • dati: candele da 5 minuti degli ultimi 60 giorni (il massimo gratuito di Yahoo); le 15 minuti si ricavano da quelle
  • tutte le operazioni si chiudono entro la fine della giornata: niente commissioni notturne
  • costi: spread di Capital.com + un po' di scivolamento, per ogni operazione; poi tutto si rifà con i costi RADDOPPIATI
  • strategie provate (acquisti E vendite):
      1. Rottura della prima candela da 5 minuti (Zarattini e Aziz 2023, sul Nasdaq)
      2. Rottura del range dei primi 30 minuti
      3. Rottura dei massimi/minimi delle ultime 20 candele (momentum)
      4. Ritorno alla VWAP dopo un allungo (mean reversion)
      5. Ripartenza dalla VWAP nel verso del trend della giornata
      6. RSI a 2 periodi estremo nel verso del trend
      7. Bande di Bollinger: si scommette sul rientro
      8. Momentum dell'ultima mezz'ora (Gao, Han, Li e Zhou 2018)
      9. ENTRATE A CASO (moneta): il termine di paragone. Una regola che non batte il caso non vale niente.
  • regola d'esame fissata PRIMA di vedere i risultati (severa, perché proviamo tante combinazioni e qualcuna
    sembrerà buona solo per fortuna):
      almeno 80 operazioni, profit factor >= 1,2, ancora >= 1,05 con i costi raddoppiati,
      t-statistico >= 3,5 (quanto è difficile che sia fortuna: con ~180 prove, sotto 3,5 qualcuna passa per caso;
      lo dimostra la prova sui prezzi inventati), positiva in ENTRAMBE le metà del periodo.
L'esito va in ricerca_minuti.json e NON cambia cosa fa il bot finché non decidiamo insieme.

Uso:  python ricerca_minuti.py         (su GitHub: Actions -> Ricerca minuti -> Run workflow)
      TUTOR_DEMO=1 python ricerca_minuti.py    prova su prezzi inventati (a caso): non deve promuovere niente
"""
from __future__ import annotations

import json
import math
import os
from datetime import datetime
from pathlib import Path
from zoneinfo import ZoneInfo

import numpy as np
import pandas as pd

ESITO = Path(os.environ.get("ESITO_MINUTI", "ricerca_minuti.json"))
DEMO = os.environ.get("TUTOR_DEMO") == "1"
EURO_PER_R = 1000.0            # con il piano del bot: 1% di 100.000 € a operazione

# nome: (ticker Yahoo, nome su Capital.com, fuso, inizio, fine sessione, costo andata+ritorno in % del prezzo)
# Costi: spread indicativi di Capital.com (US100 ~1,8 punti, US500 ~0,6-0,8, Germany 40 ~1,5 punti base,
# oro ~0,30, EUR/USD ~0,6 pip) + scivolamento prudente. Nasdaq e S&P si studiano sugli ETF QQQ e SPY, che li
# seguono fedelmente e hanno i volumi (servono per la VWAP).
MERCATI = {
    "Nasdaq 100": ("QQQ", "US100", "America/New_York", "09:30", "16:00", 0.00012),
    "S&P 500": ("SPY", "US500", "America/New_York", "09:30", "16:00", 0.00015),
    "DAX": ("^GDAXI", "Germany 40", "Europe/Berlin", "09:00", "17:30", 0.00020),
    "Oro": ("GC=F", "Gold", "Europe/London", "08:00", "21:00", 0.00012),
    "Euro / Dollaro": ("EURUSD=X", "EUR/USD", "Europe/London", "08:00", "21:00", 0.00007),
    "Bitcoin": ("BTC-USD", "Bitcoin", "UTC", "00:00", "23:55", 0.00080),
}
ESAME = {"min_operazioni": 80, "profit_factor": 1.2, "pf_costi_doppi": 1.05, "t_stat": 3.5}


# ------------------------------------------------------------------------------
# DATI
# ------------------------------------------------------------------------------
def _demo(ticker: str) -> pd.DataFrame:
    """Prezzi inventati, puro caso: nessuna regola dovrebbe guadagnare qui dopo i costi."""
    rng = np.random.default_rng(sum(map(ord, ticker)))
    idx = pd.date_range(end=pd.Timestamp.now(tz="UTC").floor("5min"), periods=60 * 288, freq="5min")
    ritorni = rng.normal(0, 0.0012, len(idx))
    close = 100 * np.exp(np.cumsum(ritorni))
    op = np.r_[close[0], close[:-1]]
    ampiezza = np.abs(rng.normal(0, 0.0008, len(idx))) * close
    return pd.DataFrame({"Open": op, "High": np.maximum(op, close) + ampiezza,
                         "Low": np.minimum(op, close) - ampiezza, "Close": close,
                         "Volume": rng.integers(1000, 5000, len(idx))}, index=idx)


def scarica(ticker: str) -> pd.DataFrame | None:
    if DEMO:
        return _demo(ticker)
    import yfinance as yf
    df = yf.download(ticker, period="60d", interval="5m", auto_adjust=True, progress=False)
    if df is None or df.empty:
        return None
    if isinstance(df.columns, pd.MultiIndex):
        df.columns = df.columns.get_level_values(0)
    if "Volume" not in df:
        df["Volume"] = 0
    df = df[["Open", "High", "Low", "Close", "Volume"]].dropna(subset=["Open", "High", "Low", "Close"])
    if df.index.tz is None:
        df.index = df.index.tz_localize("UTC")
    return df


def prepara(df: pd.DataFrame, fuso: str, inizio: str, fine: str, minuti: int) -> pd.DataFrame:
    """Solo le ore della sessione, nel fuso del mercato; aggiunge giorno, indicatori e VWAP della giornata."""
    df = df.copy()
    df.index = df.index.tz_convert(fuso)
    df = df.between_time(inizio, fine, inclusive="left")
    if minuti != 5:
        df = (df.resample(f"{minuti}min", label="left", closed="left")
                .agg({"Open": "first", "High": "max", "Low": "min", "Close": "last", "Volume": "sum"})
                .dropna(subset=["Open"]))
    df["giorno"] = df.index.date
    prec = df["Close"].shift()
    tr = pd.concat([df["High"] - df["Low"], (df["High"] - prec).abs(), (df["Low"] - prec).abs()], axis=1).max(axis=1)
    df["ATR"] = tr.ewm(alpha=1 / 14, adjust=False).mean()
    tipico = (df["High"] + df["Low"] + df["Close"]) / 3
    vol = df["Volume"].astype(float)
    if vol.sum() == 0:
        vol = pd.Series(1.0, index=df.index)            # senza volumi (indici, valute): media semplice del giorno
    vol = vol.where(vol > 0, 1.0)
    df["VWAP"] = (tipico * vol).groupby(df["giorno"]).cumsum() / vol.groupby(df["giorno"]).cumsum()
    delta = df["Close"].diff()
    su = delta.clip(lower=0).ewm(alpha=1 / 2, adjust=False).mean()
    giu = (-delta.clip(upper=0)).ewm(alpha=1 / 2, adjust=False).mean()
    df["RSI2"] = 100 - 100 / (1 + su / giu.replace(0, np.nan))
    df["EMA50"] = df["Close"].ewm(span=50, adjust=False).mean()
    media = df["Close"].rolling(20).mean()
    dev = df["Close"].rolling(20).std()
    df["BB_media"], df["BB_su"], df["BB_giu"] = media, media + 2 * dev, media - 2 * dev
    df["max20"] = df["High"].shift().rolling(20).max()
    df["min20"] = df["Low"].shift().rolling(20).min()
    return df.dropna(subset=["ATR"])


# ------------------------------------------------------------------------------
# UNA OPERAZIONE: entra all'apertura della candela j, esce a stop, obiettivo o fine giornata
# (se nella stessa candela si toccano sia stop sia obiettivo, si conta lo stop: ipotesi prudente)
# ------------------------------------------------------------------------------
def esegui(O, H, L, C, j: int, fine: int, lato: int, stop: float, tp: float | None, costo: float,
           data) -> tuple[dict, int] | None:
    ingresso = O[j]
    distanza = abs(ingresso - stop)
    if not distanza > 0 or (lato > 0 and stop >= ingresso) or (lato < 0 and stop <= ingresso):
        return None
    uscita, k = None, fine
    for k in range(j, fine + 1):
        if lato > 0:
            if k > j and O[k] <= stop:
                uscita = O[k]; break
            if L[k] <= stop:
                uscita = stop; break
            if tp is not None and H[k] >= tp:
                uscita = O[k] if k > j and O[k] >= tp else tp; break
        else:
            if k > j and O[k] >= stop:
                uscita = O[k]; break
            if H[k] >= stop:
                uscita = stop; break
            if tp is not None and L[k] <= tp:
                uscita = O[k] if k > j and O[k] <= tp else tp; break
    if uscita is None:
        uscita, k = C[fine], fine
    lordo = lato * (uscita - ingresso) / distanza
    costo_r = costo * ingresso / distanza
    return {"data": data, "lordo": lordo, "costo": costo_r}, k


# ------------------------------------------------------------------------------
# STRATEGIE: ognuna riceve un giorno (array) e restituisce le operazioni
# ------------------------------------------------------------------------------
def _arr(g: pd.DataFrame) -> dict:
    return {c: g[c].to_numpy() for c in ("Open", "High", "Low", "Close", "ATR", "VWAP", "RSI2", "EMA50",
                                          "BB_media", "BB_su", "BB_giu", "max20", "min20")}


def orb_prima_candela(g, a, costo, minuti, rr):
    """Zarattini e Aziz: la prima candela da 5 minuti dà il verso; stop all'altro estremo della candela."""
    if minuti != 5 or len(g) < 3:
        return []
    O, H, L, C = a["Open"], a["High"], a["Low"], a["Close"]
    lato = 1 if C[0] > O[0] else -1 if C[0] < O[0] else 0
    if not lato:
        return []
    stop = L[0] if lato > 0 else H[0]
    ingresso = O[1]
    tp = None if rr is None else ingresso + lato * rr * abs(ingresso - stop)
    r = esegui(O, H, L, C, 1, len(g) - 1, lato, stop, tp, costo, g.index[1])
    return [r[0]] if r else []


def orb_30(g, a, costo, minuti, rr):
    """Range dei primi 30 minuti: la prima chiusura fuori dal range apre nel verso della rottura."""
    n = 30 // minuti
    O, H, L, C = a["Open"], a["High"], a["Low"], a["Close"]
    if len(g) < n + 3:
        return []
    alto, basso = H[:n].max(), L[:n].min()
    ultima = len(g) - max(1, 60 // minuti)              # nessuna entrata nell'ultima ora
    for i in range(n, ultima):
        lato = 1 if C[i] > alto else -1 if C[i] < basso else 0
        if lato:
            stop = basso if lato > 0 else alto
            ingresso = O[i + 1]
            tp = None if rr is None else ingresso + lato * rr * abs(ingresso - stop)
            r = esegui(O, H, L, C, i + 1, len(g) - 1, lato, stop, tp, costo, g.index[i + 1])
            return [r[0]] if r else []
    return []


def _ciclo(g, a, costo, minuti, segnale, max_op=3):
    """Ciclo comune: al massimo max_op operazioni al giorno, una alla volta, niente entrate nell'ultima mezz'ora."""
    O, H, L, C = a["Open"], a["High"], a["Low"], a["Close"]
    fine = len(g) - 1
    ultima = len(g) - max(1, 30 // minuti)
    out, i = [], max(1, 15 // minuti)
    while i < ultima and len(out) < max_op:
        s = segnale(a, i)
        if s:
            lato, stop, tp = s
            r = esegui(O, H, L, C, i + 1, fine, lato, stop, tp, costo, g.index[i + 1])
            if r:
                out.append(r[0])
                i = r[1] + 1
                continue
        i += 1
    return out


def rottura_20(rr):
    def f(g, a, costo, minuti, _rr=None):
        def segnale(a, i):
            if np.isnan(a["max20"][i]):
                return None
            atr, ingresso = a["ATR"][i], a["Close"][i]
            if a["Close"][i] > a["max20"][i]:
                s = ingresso - 1.5 * atr
                return 1, s, ingresso + rr * 1.5 * atr
            if a["Close"][i] < a["min20"][i]:
                s = ingresso + 1.5 * atr
                return -1, s, ingresso - rr * 1.5 * atr
            return None
        return _ciclo(g, a, costo, minuti, segnale)
    return f


def ritorno_vwap(soglia):
    def f(g, a, costo, minuti, _rr=None):
        def segnale(a, i):
            atr, c, v = a["ATR"][i], a["Close"][i], a["VWAP"][i]
            if c < v - soglia * atr:
                return 1, c - 1.5 * atr, v
            if c > v + soglia * atr:
                return -1, c + 1.5 * atr, v
            return None
        return _ciclo(g, a, costo, minuti, segnale)
    return f


def ripartenza_vwap(rr):
    def f(g, a, costo, minuti, _rr=None):
        passo = max(1, 30 // minuti)
        def segnale(a, i):
            if i < passo:
                return None
            atr, c, v, o = a["ATR"][i], a["Close"][i], a["VWAP"][i], a["Open"][i]
            sale = v > a["VWAP"][i - passo]
            if sale and a["Low"][i] <= v < c and c > o:
                return 1, c - atr, c + rr * atr
            if not sale and a["High"][i] >= v > c and c < o:
                return -1, c + atr, c - rr * atr
            return None
        return _ciclo(g, a, costo, minuti, segnale)
    return f


def rsi2_trend(g, a, costo, minuti, _rr=None):
    def segnale(a, i):
        atr, c, r, e = a["ATR"][i], a["Close"][i], a["RSI2"][i], a["EMA50"][i]
        if np.isnan(r):
            return None
        if c > e and r < 5:
            return 1, c - 1.5 * atr, c + atr
        if c < e and r > 95:
            return -1, c + 1.5 * atr, c - atr
        return None
    return _ciclo(g, a, costo, minuti, segnale)


def bollinger(g, a, costo, minuti, _rr=None):
    def segnale(a, i):
        atr, c = a["ATR"][i], a["Close"][i]
        if np.isnan(a["BB_media"][i]):
            return None
        if c < a["BB_giu"][i]:
            return 1, c - 1.5 * atr, a["BB_media"][i]
        if c > a["BB_su"][i]:
            return -1, c + 1.5 * atr, a["BB_media"][i]
        return None
    return _ciclo(g, a, costo, minuti, segnale)


def ultima_mezzora(g, a, costo, minuti, _rr=None, chiusura_ieri=None):
    """Gao e altri: se nella prima mezz'ora (da ieri sera) il mercato è salito, si compra nell'ultima mezz'ora."""
    n = 30 // minuti
    if chiusura_ieri is None or len(g) < 2 * n + 2:
        return []
    O, H, L, C = a["Open"], a["High"], a["Low"], a["Close"]
    r1 = C[n - 1] / chiusura_ieri - 1
    lato = 1 if r1 > 0 else -1 if r1 < 0 else 0
    j = len(g) - n
    if not lato:
        return []
    stop = O[j] - lato * 1.5 * a["ATR"][j - 1]
    r = esegui(O, H, L, C, j, len(g) - 1, lato, stop, None, costo, g.index[j])
    return [r[0]] if r else []


def a_caso(seme):
    def f(g, a, costo, minuti, _rr=None):
        rng = np.random.default_rng(seme * 100003 + sum(map(ord, str(g.index[0].date()))))
        def segnale(a, i):
            if rng.random() > 3 / max(1, len(g)):
                return None
            lato = 1 if rng.random() < 0.5 else -1
            atr, c = a["ATR"][i], a["Close"][i]
            return lato, c - lato * 1.5 * atr, c + lato * 2 * 1.5 * atr
        return _ciclo(g, a, costo, minuti, segnale)
    return f


STRATEGIE = {
    "Rottura prima candela 5 min (Zarattini) · fino a sera": (orb_prima_candela, None),
    "Rottura prima candela 5 min (Zarattini) · obiettivo 2R": (orb_prima_candela, 2.0),
    "Rottura range 30 min · obiettivo 1R": (orb_30, 1.0),
    "Rottura range 30 min · obiettivo 2R": (orb_30, 2.0),
    "Rottura range 30 min · fino a sera": (orb_30, None),
    "Rottura 20 candele · obiettivo 2R": (rottura_20(2.0), None),
    "Rottura 20 candele · obiettivo 3R": (rottura_20(3.0), None),
    "Ritorno alla VWAP dopo 1,5 ATR": (ritorno_vwap(1.5), None),
    "Ritorno alla VWAP dopo 2,5 ATR": (ritorno_vwap(2.5), None),
    "Ripartenza dalla VWAP nel trend · 2R": (ripartenza_vwap(2.0), None),
    "RSI 2 estremo nel trend": (rsi2_trend, None),
    "Bollinger: rientro nella media": (bollinger, None),
    "Momentum ultima mezz'ora (Gao e altri)": (ultima_mezzora, None),
}
SEMI_CASO = 20


# ------------------------------------------------------------------------------
# MISURE
# ------------------------------------------------------------------------------
def misure(ops: list[dict], fattore_costi: float = 1.0) -> dict:
    if not ops:
        return {"operazioni": 0}
    R = np.array([o["lordo"] - fattore_costi * o["costo"] for o in ops])
    vinte, perse = R[R > 0], R[R <= 0]
    pf = float(vinte.sum() / -perse.sum()) if perse.sum() < 0 else (99.0 if len(vinte) else 0.0)
    cum = np.cumsum(R)
    dd = float((cum - np.maximum.accumulate(np.r_[0, cum])[1:]).min()) if len(cum) else 0.0
    t = float(R.mean() / (R.std(ddof=1) / math.sqrt(len(R)))) if len(R) > 1 and R.std(ddof=1) > 0 else 0.0
    return {"operazioni": int(len(R)), "win_rate": round(float(len(vinte) / len(R) * 100), 1),
            "profit_factor": round(min(pf, 99.0), 3), "R_medio": round(float(R.mean()), 4),
            "R_totale": round(float(R.sum()), 2), "euro_60_giorni": round(float(R.sum()) * EURO_PER_R),
            "peggior_discesa_euro": round(dd * EURO_PER_R), "t_stat": round(t, 2),
            "costo_medio_R": round(float(np.mean([o["costo"] for o in ops])) * fattore_costi, 3)}


def giudizio(ops: list[dict]) -> dict:
    ops = sorted(ops, key=lambda o: o["data"])
    m = misure(ops)
    if not m["operazioni"]:
        return {"base": m, "promossa": False}
    doppi = misure(ops, 2.0)
    meta = len(ops) // 2
    prima, seconda = misure(ops[:meta]), misure(ops[meta:])
    ok = (m["operazioni"] >= ESAME["min_operazioni"] and m["profit_factor"] >= ESAME["profit_factor"]
          and doppi.get("profit_factor", 0) >= ESAME["pf_costi_doppi"] and m["t_stat"] >= ESAME["t_stat"]
          and prima.get("R_totale", 0) > 0 and seconda.get("R_totale", 0) > 0)
    return {"base": m, "costi_doppi": doppi, "prima_meta": prima, "seconda_meta": seconda,
            "senza_costi": misure(ops, 0.0), "promossa": bool(ok)}


# ------------------------------------------------------------------------------
# PROGRAMMA
# ------------------------------------------------------------------------------
def main():
    print("RICERCA SUI MINUTI (candele da 5 e 15 minuti, ultimi 60 giorni)\n")
    mercati = {}
    for nome, (tk, cap, fuso, ini, fin, costo) in MERCATI.items():
        df = scarica(tk)
        if df is None or len(df) < 500:
            print(f"  {nome}: dati non disponibili, lo salto")
            continue
        mercati[nome] = (df, fuso, ini, fin, costo, cap)
        print(f"  {nome} ({tk} -> {cap}): {len(df)} candele da 5 minuti, dal {df.index[0]:%d/%m} al {df.index[-1]:%d/%m}")

    risultati, riferimenti = [], {}
    for minuti in (5, 15):
        ops_strategia = {s: [] for s in STRATEGIE} | {"ENTRATE A CASO": []}
        per_mercato = {}
        for nome, (df, fuso, ini, fin, costo, cap) in mercati.items():
            d = prepara(df, fuso, ini, fin, minuti)
            giorni = [(k, g) for k, g in d.groupby("giorno") if len(g) >= max(4, 60 // minuti)]
            riferimenti.setdefault(nome, {"compra_e_tieni_pct": round(float(d["Close"].iloc[-1] / d["Open"].iloc[0] - 1) * 100, 2),
                                          "giorni": len(giorni)})
            for s, (fn, rr) in STRATEGIE.items():
                ops = []
                chiusura_ieri = None
                for _, g in giorni:
                    a = _arr(g)
                    if fn is ultima_mezzora:
                        ops += fn(g, a, costo, minuti, rr, chiusura_ieri=chiusura_ieri)
                    else:
                        ops += fn(g, a, costo, minuti, rr)
                    chiusura_ieri = a["Close"][-1]
                for o in ops:
                    o["mercato"] = nome
                ops_strategia[s] += ops
                per_mercato[(s, nome)] = ops
            caso = []
            for seme in range(SEMI_CASO):
                fn = a_caso(seme)
                for _, g in giorni:
                    caso += fn(g, _arr(g), costo, minuti)
            per_mercato[("ENTRATE A CASO", nome)] = caso
            ops_strategia["ENTRATE A CASO"] += caso

        for s, ops in ops_strategia.items():
            g = giudizio(ops)
            if s == "ENTRATE A CASO" and g["base"].get("operazioni"):     # media di 20 tentativi: riporto a uno
                for k in ("base", "costi_doppi", "senza_costi", "prima_meta", "seconda_meta"):
                    for c in ("operazioni", "R_totale", "euro_60_giorni", "peggior_discesa_euro"):
                        if c in g.get(k, {}):
                            g[k][c] = round(g[k][c] / SEMI_CASO, 2)
                g["promossa"] = False
            risultati.append({"candele": f"{minuti} min", "strategia": s, "mercato": "tutti insieme", **g})
        for (s, nome), ops in per_mercato.items():
            if s == "ENTRATE A CASO":
                continue
            g = giudizio(ops)
            risultati.append({"candele": f"{minuti} min", "strategia": s, "mercato": nome, **g})

    promosse = [r for r in risultati if r["promossa"]]
    esito = {"data": datetime.now(ZoneInfo("Europe/Rome")).isoformat(timespec="minutes"),
             "demo": DEMO, "regola": ("almeno 80 operazioni, profit factor >= 1,2, >= 1,05 con costi doppi, "
                                      "t >= 3,5, positiva in entrambe le metà"),
             "costi": {n: m[5] for n, m in MERCATI.items()}, "mercati": riferimenti,
             "prove": len(risultati), "promosse": promosse, "risultati": risultati}
    ESITO.write_text(json.dumps(esito, indent=1, ensure_ascii=False, default=str))

    # ---- riassunto leggibile ----
    def riga(r):
        b = r["base"]
        if not b.get("operazioni"):
            return f"  {r['candele']:>6} | {r['strategia'][:52]:52} | {r['mercato'][:14]:14} | nessuna operazione"
        return (f"  {r['candele']:>6} | {r['strategia'][:52]:52} | {r['mercato'][:14]:14} | op {b['operazioni']:>5} | "
                f"vinte {b['win_rate']:>5}% | PF {b['profit_factor']:>5} | PF senza costi {r['senza_costi']['profit_factor']:>5} | "
                f"t {b['t_stat']:>5} | {b['euro_60_giorni']:>+9,} € | costo medio {b['costo_medio_R']} R"
                + ("  <== PROMOSSA" if r["promossa"] else ""))
    print("\nTUTTI I MERCATI INSIEME (1% di rischio = 1.000 € a operazione):")
    for r in [r for r in risultati if r["mercato"] == "tutti insieme"]:
        print(riga(r))
    print("\nLE 15 MIGLIORI COMBINAZIONI SU UN SINGOLO MERCATO (attenzione: con tante prove qualcuna è buona per caso):")
    singoli = sorted([r for r in risultati if r["mercato"] != "tutti insieme" and r["base"].get("operazioni", 0) >= 20],
                     key=lambda r: -r["base"]["R_totale"])
    for r in singoli[:15]:
        print(riga(r))
    print(f"\nCompra e tieni negli stessi 60 giorni: " +
          ", ".join(f"{n} {v['compra_e_tieni_pct']:+.1f}%" for n, v in riferimenti.items()))
    print(f"\nPROMOSSE: {len(promosse)} su {len(risultati)} prove")
    for r in promosse:
        print(riga(r))
    print(f"\nEsito salvato in {ESITO}")


if __name__ == "__main__":
    main()
