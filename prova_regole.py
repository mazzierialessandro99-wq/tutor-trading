"""
PROVA DI DUE REGOLE "ANTI-ERRORE" per la Palestra — le misuriamo sul passato prima di usarle.

  pausa   dopo uno stop su un mercato, lì niente nuove operazioni per 10 giorni ("non rifare lo stesso errore")
  stretto stop a 1,5 ATR invece di 2 (si chiude prima quando va male; take profit sempre al doppio)
Versioni: base · pausa · stretto · stretto + pausa. Strategia della Palestra (ritracciamento, TP 1:2), ultimi 3 anni,
costi inclusi, 20 mercati + 54 mai visti. Esito in prova_regole.json (sul branch dati).
Uso:  python prova_regole.py      (su GitHub: Actions -> Prova regole -> Run workflow)
"""
from __future__ import annotations

import json

import numpy as np
import pandas as pd

import backtest as B
import logica as L
import ricerca as R

PAUSA_GIORNI = 10


def prova(indicatori: dict, piano: dict, capitale: float, pausa: bool) -> dict:
    nomi = {t: n for n, (t, _) in (L.ASSET | L.ASSET_EXTRA).items()}
    candidati, inizio = [], None
    for t, df in indicatori.items():
        limite = df.index[-1] - pd.DateOffset(years=B.ANNI)
        inizio = limite if inizio is None else min(inizio, limite)
        for i in R.segnali(df, "ritracciamento"):
            if i < L.EMA_PERIODO or df.index[i] < limite:
                continue
            o = R.simula(df, i, 2.0, False, t)
            if o:
                o.update({"ticker": t, "mercato": nomi.get(t, t), "rischio_pct": L.rischio_per(t, piano)})
                candidati.append(o)
    candidati.sort(key=lambda c: c["entrata"])
    max_aperte = int(piano.get("max_posizioni_aperte", 3))
    aperte, operazioni, ultimo_stop = [], [], {}
    for c in candidati:
        aperte = [a for a in aperte if a["uscita"] > c["entrata"]]
        # lo stop di un'operazione chiusa si "vede" solo se è già successo prima di questa entrata
        for a in operazioni:
            if a["esito"] == "stop" and a["uscita"] <= c["entrata"]:
                ultimo_stop[a["ticker"]] = max(ultimo_stop.get(a["ticker"], a["uscita"]), a["uscita"])
        if pausa and c["ticker"] in ultimo_stop and (c["entrata"] - ultimo_stop[c["ticker"]]).days < PAUSA_GIORNI:
            continue
        if len(aperte) >= max_aperte or any(a["ticker"] == c["ticker"] for a in aperte):
            continue
        c = dict(c, euro=c["R"] * capitale * c["rischio_pct"] / 100)
        aperte.append(c)
        operazioni.append(c)
    return B.riassunto(operazioni, capitale, inizio)


def main():
    import sentinella as S
    piano = L.carica_piano()
    capitale = float(piano.get("capitale", 1000))
    base = [t for t, _ in L.ASSET.values()]
    extra = [t for t, _ in L.ASSET_EXTRA.values()]
    dati = S.scarica_tutti(base + extra, periodo="5y")
    ind = {t: B.segnali_mercato(d) for t, d in dati.items() if len(d) >= L.EMA_PERIODO + 60}
    gruppi = {"20 mercati": {t: ind[t] for t in base if t in ind}, "mai visti": {t: ind[t] for t in extra if t in ind}}
    esito = {"data": pd.Timestamp.now(tz="Europe/Rome").isoformat(timespec="minutes"), "risultati": []}
    print(f"{'Versione':<16}{'Gruppo':<12}| {'Op':>4}{'Vinte':>7}{'PF':>6}{'Ris.':>8}{'Discesa':>9}")
    originale = L.STOP_ATR
    for nome, stop, pausa in (("base", 2.0, False), ("pausa", 2.0, True), ("stretto", 1.5, False), ("stretto+pausa", 1.5, True)):
        L.STOP_ATR = stop
        for g, ind_g in gruppi.items():
            r = prova(ind_g, piano, capitale, pausa)
            if not r.get("n"):
                continue
            print(f"{nome:<16}{g:<12}| {r['n']:>4}{r['win_rate']:>6.0f}%{r['profit_factor']:>6.2f}{r['rendimento_pct']:>7.1f}%{r['max_dd_pct']:>8.1f}%")
            esito["risultati"].append({"versione": nome, "gruppo": g, "operazioni": int(r["n"]),
                                       "win_rate": round(float(r["win_rate"]), 1), "profit_factor": round(float(r["profit_factor"]), 3),
                                       "rendimento_pct": round(float(r["rendimento_pct"]), 2), "max_dd_pct": round(float(r["max_dd_pct"]), 2)})
    L.STOP_ATR = originale
    with open("prova_regole.json", "w", encoding="utf-8") as f:
        json.dump(esito, f, indent=1, ensure_ascii=False)
    print("\nEsito salvato in prova_regole.json")


if __name__ == "__main__":
    main()
