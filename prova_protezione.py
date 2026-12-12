"""
PROVA DELLA PROTEZIONE sulla strategia migliore (rottura dei massimi a 55 giorni, take profit 1:3, solo con il
mercato USA in trend) — prima di attivarle insieme sul Demo, misuriamo sul passato se le regole nuove la aiutano o la frenano.

Versioni (tutte con costi e commissioni notturne, ultimi 3 anni, 20 mercati + 54 mai visti):
  senza protezione       la strategia come l'ha provata la ricerca
  protezione attuale     stop al prezzo d'ingresso da +0,5R, da +1R lo stop segue il massimo a 0,5R (quella attiva ora)
  protezione larga       stop al prezzo d'ingresso da +1R, da +2R lo stop segue il massimo a 1R
  solo pareggio a +1R    stop al prezzo d'ingresso da +1R, poi niente
  ... e ognuna con il LIMITE PER SETTORE (una sola operazione per settore), come nel bot.
La protezione lavora "da domani": il massimo di oggi sposta lo stop per il giorno dopo (il bot controlla ogni 30 minuti,
quindi nella realtà reagisce un po' prima: la prova è leggermente prudente).
Esito in prova_protezione.json (branch dati). Non cambia il bot.
Uso:  python prova_protezione.py      (su GitHub: Actions -> Prova protezione -> Run workflow)
"""
from __future__ import annotations

import json

import pandas as pd

import backtest as B
import logica as L
import ricerca as R

STRATEGIA, RR, FILTRO = "rottura", 3.0, "trend"
VERSIONI = {                       # nome: (pareggio da, insegui da, distanza inseguimento)  in volte il rischio
    "senza protezione": None,
    "protezione attuale (0,5R / 1R)": (0.5, 1.0, 0.5),
    "protezione larga (1R / 2R)": (1.0, 2.0, 1.0),
    "solo pareggio a +1R": (1.0, None, None),
}


def simula_protetta(prot):
    def simula(df, i, rr, pareggio, t, corto=False):
        if prot is None:
            return R.simula(df, i, rr, False, t)
        da_pareggio, da_insegui, dist = prot
        if i + 1 >= len(df):
            return None
        O, H, Lo, C = (df[c].to_numpy() for c in ("Open", "High", "Low", "Close"))
        ingresso = O[i + 1]
        r = L.STOP_ATR * df["ATR"].iloc[i]
        if not r > 0:
            return None
        stop, tp = ingresso - r, ingresso + rr * r
        fine = min(len(df) - 1, i + B.MAX_GIORNI)
        massimo, uscita, esito, j_fine = ingresso, None, None, fine
        for j in range(i + 1, fine + 1):
            if j > i + 1 and O[j] <= stop:
                uscita, esito, j_fine = O[j], "stop", j
                break
            if Lo[j] <= stop:
                uscita, esito, j_fine = stop, "stop", j
                break
            if H[j] >= tp:
                uscita, esito, j_fine = tp, "take profit", j
                break
            massimo = max(massimo, H[j])                      # vale da domani
            if massimo >= ingresso + da_pareggio * r:
                stop = max(stop, ingresso)
            if da_insegui is not None and massimo >= ingresso + da_insegui * r:
                stop = max(stop, massimo - dist * r)
        if uscita is None:
            if fine == len(df) - 1 and fine - i < B.MAX_GIORNI:
                return None
            uscita, esito = C[fine], "tempo scaduto"
        giorni = max(1, (df.index[j_fine] - df.index[i + 1]).days)
        rr_netto = (uscita - ingresso) / r - B.COSTO_PCT * abs(ingresso) / r \
            - abs(ingresso) * B.swap_annuo(t) / 365 * giorni / r
        if esito == "stop" and uscita >= ingresso:
            esito = "protetta"
        return {"entrata": df.index[i + 1], "uscita": df.index[j_fine], "esito": esito, "R": rr_netto}
    return simula


def prova(indicatori, reg, piano, capitale, simula, settore: bool) -> dict:
    nomi = {t: n for n, (t, _) in (L.ASSET | L.ASSET_EXTRA).items()}
    candidati, inizio = [], None
    for t, df in indicatori.items():
        limite = df.index[-1] - pd.DateOffset(years=B.ANNI)
        inizio = limite if inizio is None else min(inizio, limite)
        for i in R.segnali(df, STRATEGIA):
            if i < L.EMA_PERIODO or df.index[i] < limite:
                continue
            o = simula(df, i, RR, False, t)
            if o:
                o.update({"ticker": t, "mercato": nomi.get(t, t), "rischio_pct": L.rischio_per(t, piano)})
                candidati.append(o)
    candidati.sort(key=lambda c: c["entrata"])
    max_aperte = int(piano.get("max_posizioni_aperte", 3))
    max_settore = int(piano.get("max_per_settore", 1))
    aperte, operazioni = [], []
    for c in candidati:
        if not R.permesso(reg, c["entrata"], FILTRO):
            continue
        aperte = [a for a in aperte if a["uscita"] > c["entrata"]]
        if len(aperte) >= max_aperte or any(a["ticker"] == c["ticker"] for a in aperte):
            continue
        if settore and L.settore(c["ticker"]) and \
                sum(L.settore(a["ticker"]) == L.settore(c["ticker"]) for a in aperte) >= max_settore:
            continue
        c = dict(c, euro=c["R"] * capitale * c["rischio_pct"] / 100)
        aperte.append(c)
        operazioni.append(c)
    r = B.riassunto(operazioni, capitale, inizio)
    if r.get("n"):
        r["protette"] = sum(o["esito"] == "protetta" for o in operazioni)
        r["take_profit"] = sum(o["esito"] == "take profit" for o in operazioni)
    return r


def main():
    import sentinella as S
    piano = L.carica_piano()
    capitale = float(piano.get("capitale", 1000))
    base = [t for t, _ in L.ASSET.values()]
    extra = [t for t, _ in L.ASSET_EXTRA.values()]
    dati = S.scarica_tutti(base + extra + ["^GSPC"], periodo="5y")
    reg = R.regime(dati["^GSPC"])
    ind = {t: B.segnali_mercato(d) for t, d in dati.items() if len(d) >= L.EMA_PERIODO + 60}
    gruppi = {"20 mercati": {t: ind[t] for t in base if t in ind}, "mai visti": {t: ind[t] for t in extra if t in ind}}
    esito = {"data": pd.Timestamp.now(tz="Europe/Rome").isoformat(timespec="minutes"),
             "strategia": f"{STRATEGIA} · TP 1:{RR:.0f} · {FILTRO}", "risultati": []}
    print(f"Strategia: {esito['strategia']} · costi inclusi\n")
    print(f"{'Versione':<32}{'Settore':<9}{'Gruppo':<12}| {'Op':>4}{'Vinte':>7}{'PF':>6}{'Ris.':>8}{'Discesa':>9}{'TP':>5}{'Prot.':>6}")
    for nome, prot in VERSIONI.items():
        sim = simula_protetta(prot)
        for settore in (False, True):
            for g, ind_g in gruppi.items():
                r = prova(ind_g, reg, piano, capitale, sim, settore)
                if not r.get("n"):
                    continue
                print(f"{nome:<32}{('sì' if settore else 'no'):<9}{g:<12}| {r['n']:>4}{r['win_rate']:>6.0f}%"
                      f"{r['profit_factor']:>6.2f}{r['rendimento_pct']:>7.1f}%{r['max_dd_pct']:>8.1f}%"
                      f"{r['take_profit']:>5}{r['protette']:>6}")
                esito["risultati"].append({"versione": nome, "limite_settore": settore, "gruppo": g,
                                           "operazioni": int(r["n"]), "win_rate": round(float(r["win_rate"]), 1),
                                           "profit_factor": round(float(min(r["profit_factor"], 99)), 3),
                                           "rendimento_pct": round(float(r["rendimento_pct"]), 2),
                                           "max_dd_pct": round(float(r["max_dd_pct"]), 2),
                                           "take_profit": int(r["take_profit"]), "protette": int(r["protette"])})
    with open("prova_protezione.json", "w", encoding="utf-8") as f:
        json.dump(esito, f, indent=1, ensure_ascii=False)
    print("\nEsito salvato in prova_protezione.json")


if __name__ == "__main__":
    main()
