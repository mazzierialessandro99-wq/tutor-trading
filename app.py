"""
TUTOR DI TRADING — app personale in stile app di trading, con il bot e la sua chat.
NON invia ordini dall'app: le operazioni le fa il bot sul conto DEMO (Capital.com) oppure le inserisci tu.

Avvio sul PC:  streamlit run app.py
"""
from __future__ import annotations

import hashlib
import importlib
import json
import os
import re
import urllib.request

import numpy as np
import pandas as pd
import plotly.graph_objects as go
import streamlit as st
import streamlit.components.v1 as components

import backtest
import capital
import chat_bot
import coach
import eventi
import logica as L
import sentinella

# Streamlit Cloud ricarica solo questo file dopo un aggiornamento: ricarichiamo i moduli per averli sempre aggiornati
L = importlib.reload(L)
capital = importlib.reload(capital)
sentinella = importlib.reload(sentinella)
backtest = importlib.reload(backtest)
coach = importlib.reload(coach)
eventi = importlib.reload(eventi)
chat_bot = importlib.reload(chat_bot)

st.set_page_config(page_title="Tutor di Trading", page_icon="📈", layout="centered", initial_sidebar_state="collapsed")

PIANO = L.carica_piano()
MERCATI = L.mercati(PIANO)          # quelli che il bot sorveglia (base o esteso)
DEMO = os.environ.get("TUTOR_DEMO") == "1"      # solo per le prove dello sviluppatore, senza internet
URL_DATI = "https://raw.githubusercontent.com/mazzierialessandro99-wq/tutor-trading/dati/"

# ==============================================================================
# TEMA (segue il telefono) E STILE
# ==============================================================================
SCURO = (getattr(st.context.theme, "type", None) or "dark") == "dark"
if SCURO:
    T = dict(bg="#06070b", surf="#0e1017", surf2="#171a24", bordo="#1e2230", testo="#f2f5fb", testo2="#b9c0d0",
             muto="#7d8599", acc="#38d9ff", acc2="#8b5cff", su="#3df2a5", giu="#ff4d6d")
else:
    T = dict(bg="#f4f6fb", surf="#ffffff", surf2="#eef1f7", bordo="#e2e6ef", testo="#0b0e16", testo2="#3e4556",
             muto="#6b7386", acc="#0aa5d6", acc2="#6d3cff", su="#0aa86f", giu="#e5384b")
SEMAFORO = {"VERDE": T["su"], "GIALLO": "#f5a524", "ROSSO": T["giu"]}

st.markdown(f"<style>:root{{{';'.join(f'--{k}:{v}' for k, v in T.items())}}}</style>", unsafe_allow_html=True)
st.markdown("""
<style>
@import url('https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700;800&family=Space+Grotesk:wght@500;600;700&display=swap');
html, body, .stApp, button, input, textarea, p, div, span, li {font-family: 'Inter', system-ui, sans-serif;}
.stApp {background: var(--bg);}
[data-testid="stHeader"], [data-testid="stDecoration"], [data-testid="stToolbar"] {display: none;}
.block-container {padding: 3.4rem 1rem 3rem; max-width: 560px;}
p, li {line-height: 1.5;}

/* barra di navigazione in basso, come un'app */
.st-key-navbar {position: fixed; left: 0; right: 0; top: 0; bottom: auto !important; z-index: 1000; background: var(--surf);
               border-top: 1px solid var(--bordo); padding: 6px 8px calc(8px + env(safe-area-inset-bottom));}
.st-key-navbar > div {max-width: 560px; margin: 0 auto;}
.st-key-navbar [data-testid="stButtonGroup"], .st-key-navbar [data-testid="stButtonGroup"] > div {width: 100%;}
.st-key-navbar button {flex: 1; border: none !important; background: transparent !important; min-height: 54px;
                      border-radius: 14px !important; padding: 2px !important; box-shadow: none !important;}
.st-key-navbar button p {font-size: .68rem !important; font-weight: 600; color: var(--muto);}
.st-key-navbar button > div > span {flex-direction: column !important; gap: 1px !important;}
.st-key-navbar button [data-testid="stIconMaterial"] {font-size: 1.5rem; color: var(--muto); margin: 0 !important;}
.st-key-navbar button[aria-checked="true"] p, .st-key-navbar button[aria-checked="true"] [data-testid="stIconMaterial"] {color: var(--acc) !important; font-weight: 700;}
.st-key-navbar button[aria-checked="true"] {background: color-mix(in srgb, var(--acc) 13%, transparent) !important;}

/* testate */
.top {display: flex; align-items: center; justify-content: space-between; margin: 2px 0 14px;}
.top-l {display: flex; align-items: center; gap: 10px;}
.top h1 {font-size: 1.5rem; font-weight: 800; margin: 0; padding: 0; color: var(--testo); letter-spacing: -.02em;}
.pill {font-size: .72rem; font-weight: 700; padding: 5px 10px; border-radius: 999px; background: var(--surf);
       border: 1px solid var(--bordo); color: var(--testo2); white-space: nowrap;}
.sez {display: flex; justify-content: space-between; align-items: baseline; margin: 22px 2px 8px;}
.sez h3 {font-size: 1.02rem; font-weight: 700; margin: 0; padding: 0; color: var(--testo);}
.sez span {font-size: .8rem; color: var(--muto);}

/* saldo grande */
.saldo-k {color: var(--muto); font-size: .85rem; font-weight: 500;}
.saldo {font-size: 2.6rem; font-weight: 800; letter-spacing: -.03em; color: var(--testo); line-height: 1.1; margin: 2px 0;}
.saldo small {font-size: 1.4rem; color: var(--muto); font-weight: 700;}
.var {font-weight: 700; font-size: .92rem;}

/* schede e righe */
.card {background: var(--surf); border: 1px solid var(--bordo); border-radius: 20px; padding: 14px 16px; margin: 8px 0;}
.card .t {font-weight: 700; color: var(--testo); margin-bottom: 2px;}
.txt {color: var(--testo2); font-size: .92rem; line-height: 1.5;}
.txt b {color: var(--testo);}
.nota {color: var(--muto); font-size: .8rem; line-height: 1.45;}
.lista-card {background: var(--surf); border: 1px solid var(--bordo); border-radius: 20px; padding: 2px 14px; margin: 8px 0;}
.riga {display: flex; align-items: center; gap: 12px; padding: 11px 0; border-bottom: 1px solid var(--bordo);}
.lista-card .riga:last-child {border-bottom: none;}
.logo {flex: 0 0 40px; height: 40px; border-radius: 50%; display: flex; align-items: center; justify-content: center;
       font-weight: 800; font-size: .8rem; color: #fff; position: relative;}
.logo i {position: absolute; right: -1px; bottom: -1px; width: 12px; height: 12px; border-radius: 50%; border: 2px solid var(--surf);}
.r-c {flex: 1; min-width: 0;}
.r-t {font-weight: 600; color: var(--testo); font-size: .95rem; white-space: nowrap; overflow: hidden; text-overflow: ellipsis;}
.r-s {color: var(--muto); font-size: .78rem; margin-top: 1px;}
.r-d {text-align: right; flex: 0 0 auto;}
.r-p {font-weight: 600; color: var(--testo); font-size: .92rem;}
.r-v {font-size: .78rem; font-weight: 600;}

/* righe toccabili: un pulsante invisibile sopra la riga */
.st-key-lista_mercati {background: var(--surf); border: 1px solid var(--bordo); border-radius: 20px; padding: 2px 14px; gap: 0 !important;}
[class*="st-key-tap_"] {position: relative; gap: 0 !important;}
[class*="st-key-tap_"] + [class*="st-key-tap_"] {border-top: 1px solid var(--bordo);}
[class*="st-key-tap_"] .riga {border-bottom: none;}
[class*="st-key-tap_"] [data-testid="stMarkdownContainer"], [class*="st-key-tap_"] [data-testid="stMarkdown"] {margin-bottom: 0 !important;}
[class*="st-key-tap_"] [class*="st-key-btn_"], [class*="st-key-lez_"] [class*="st-key-apri_"] {position: absolute !important; inset: 0 !important;
   z-index: 5; width: 100% !important; max-width: none !important; height: 100% !important; margin: 0 !important; cursor: pointer;}
[class*="st-key-tap_"] [class*="st-key-btn_"] * {width: 100% !important; height: 100% !important;}
[class*="st-key-tap_"] [class*="st-key-btn_"] button {opacity: 0;}

/* azioni rapide */
.st-key-azioni {gap: 8px !important; margin-top: 6px;}
.st-key-azioni [data-testid="stButton"] button {flex-direction: column; height: 76px; border-radius: 20px;
     background: var(--surf); border: 1px solid var(--bordo); color: var(--testo);}
.st-key-azioni button p {font-size: .74rem !important; font-weight: 600;}
.st-key-azioni [data-testid="stButton"] {flex: 1 1 0; min-width: 0;}
.st-key-azioni button {padding: 6px 2px !important; min-width: 0;}
.st-key-azioni button > div > span, .st-key-azioni button > div {flex-direction: column !important; gap: 2px !important;}
.st-key-azioni button [data-testid="stIconMaterial"] {font-size: 1.55rem; color: var(--acc); margin: 0 0 2px !important;}
.stButton button {border-radius: 14px; font-weight: 600;}
.st-key-indietro button {border: none; background: transparent; padding: 0; min-height: 0; color: var(--acc);}

/* robot e chat */
.robot {animation: galleggia 3.4s ease-in-out infinite; flex: 0 0 auto;}
.robot .occhi {transform-origin: 50px 45px; animation: battito 5s infinite;}
.robot .luce {animation: respira 2.2s ease-in-out infinite;}
@keyframes battito {0%, 92%, 100% {transform: scaleY(1);} 95% {transform: scaleY(.1);}}
@keyframes respira {0%, 100% {opacity: .9;} 50% {opacity: .35;}}
@keyframes galleggia {0%, 100% {transform: translateY(0);} 50% {transform: translateY(-2px);}}
.bot-card {display: flex; gap: 12px; align-items: center; background: linear-gradient(135deg,
           color-mix(in srgb, var(--acc) 22%, var(--surf)), color-mix(in srgb, var(--acc2) 16%, var(--surf)));
           border: 1px solid var(--bordo); border-radius: 22px; padding: 14px; margin: 14px 0 8px;}
.bot-card .n {font-weight: 700; color: var(--testo); display: flex; align-items: center; gap: 6px;}
.dot {width: 8px; height: 8px; border-radius: 50%; display: inline-block; animation: respira 1.6s infinite;}
.msg {display: flex; gap: 8px; margin: 10px 0; align-items: flex-end;}
.msg.io {justify-content: flex-end;}
.bub {max-width: 84%; padding: 10px 14px; border-radius: 20px; font-size: .93rem; line-height: 1.5;}
.msg.bot .bub {background: var(--surf); border: 1px solid var(--bordo); color: var(--testo2); border-bottom-left-radius: 6px;}
.msg.bot .bub b {color: var(--testo);}
.msg.io .bub {background: var(--acc); color: #fff; border-bottom-right-radius: 6px;}
.chat-hero {text-align: center; margin: 4px 0 6px;}
.chat-hero .robot {animation-duration: 4s;}
[data-testid="stChatInput"] {border-radius: 18px;}
.bub.nuovo {position: relative;}
.bub.nuovo .tx {animation: appari .35s 1.1s both;}
.bub.nuovo .puntini {position: absolute; left: 14px; top: 12px; display: flex; gap: 4px; animation: sparisci .2s 1.1s both;}
.puntini i {width: 7px; height: 7px; border-radius: 50%; background: var(--muto); animation: salta 1s infinite;}
.puntini i:nth-child(2) {animation-delay: .15s;} .puntini i:nth-child(3) {animation-delay: .3s;}
@keyframes salta {0%, 60%, 100% {transform: translateY(0); opacity: .5;} 30% {transform: translateY(-4px); opacity: 1;}}
@keyframes appari {from {opacity: 0;} to {opacity: 1;}}
@keyframes sparisci {from {opacity: 1;} to {opacity: 0; visibility: hidden;}}
.avviso {display: flex; gap: 12px; align-items: center; border-radius: 18px; padding: 12px 14px; margin: 10px 0 4px;
         background: var(--surf); border: 1px solid var(--bordo); border-left: 4px solid var(--c);}
.avviso .ic {font-size: 1.3rem;}

/* semaforo e tutor */
.sem {display: flex; align-items: center; gap: 12px; padding: 13px 15px; border-radius: 20px; margin: 10px 0 8px;
      background: var(--surf); border: 1px solid var(--bordo);}
.sem b {font-size: 1rem;}
.chips {display: flex; flex-wrap: wrap; gap: 6px; margin: 4px 0 6px;}
.chip {padding: 6px 11px; border-radius: 999px; font-weight: 600; font-size: .8rem; background: var(--surf); border: 1px solid var(--bordo); color: var(--testo);}
.ul {margin: 4px 0 0; padding: 0; list-style: none;}
.ul li {padding: 5px 0 5px 24px; position: relative; color: var(--testo2); font-size: .9rem;}
.ul li b {color: var(--testo);}
.ul li::before {position: absolute; left: 2px; top: 5px; font-weight: 800;}
.ul.si li::before {content: "✓"; color: var(--su);}
.ul.no li::before {content: "✕"; color: var(--giu);}
.stop {border-radius: 16px; padding: 11px 13px; margin: 6px 0; border: 1px solid var(--bordo); background: var(--surf);}
.stop.on {border: 1.5px solid var(--acc); background: color-mix(in srgb, var(--acc) 7%, var(--surf));}
.stop .a {display: flex; justify-content: space-between; font-weight: 700; color: var(--testo);}
.stop .b {font-size: .78rem; color: var(--muto); margin: 3px 0;}
.tag {font-size: .62rem; font-weight: 800; padding: 2px 7px; border-radius: 999px; background: var(--acc); color: #fff; margin-left: 6px; vertical-align: 2px;}
.warn {color: var(--giu); font-size: .82rem; font-weight: 600; margin-top: 3px;}
.griglia2 {display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin: 8px 0;}
.mini {background: var(--surf); border: 1px solid var(--bordo); border-radius: 18px; padding: 12px 14px;}
.mini .k {color: var(--muto); font-size: .75rem; font-weight: 500;}
.mini .v {font-size: 1.2rem; font-weight: 800; color: var(--testo); margin-top: 2px;}
.mini .s {color: var(--muto); font-size: .72rem;}
.passo {display: flex; gap: 12px; padding: 10px 0; border-bottom: 1px solid var(--bordo);}
.passo:last-child {border-bottom: none;}
.num {flex: 0 0 26px; height: 26px; border-radius: 50%; background: color-mix(in srgb, var(--acc) 15%, transparent);
      color: var(--acc); font-weight: 800; font-size: .8rem; display: flex; align-items: center; justify-content: center;}
[data-testid="stExpander"] details {border-radius: 18px; background: var(--surf); border-color: var(--bordo);}

/* ===== FUTURISTICO E MINIMALE ===== */
h1, .saldo, .kv, .tp, .r-p, .mini .v, .lez-t, .formula, .tile .tn {font-family: 'Space Grotesk', 'Inter', sans-serif !important;}
.top h1 {font-weight: 700 !important; letter-spacing: -.03em !important;}
.card, .lista-card, .mini, .op, .kpi > div, .stop, .sem, .lezc, [class*="st-key-lista_"] {
   border: 1px solid color-mix(in srgb, var(--testo) 8%, transparent) !important;
   background: linear-gradient(180deg, color-mix(in srgb, var(--surf) 80%, transparent), color-mix(in srgb, var(--surf) 55%, transparent)) !important;
   box-shadow: inset 0 1px 0 color-mix(in srgb, var(--testo) 6%, transparent);}
.sez h3 {text-transform: uppercase; font-size: .74rem !important; letter-spacing: .14em; color: var(--muto) !important; font-weight: 700 !important;}
.sez span {font-size: .72rem;}
.kic {border-radius: 50% !important;}
/* pulsanti rotondi: anelli di vetro con icona al neon */
.st-key-azioni button span:has(> [data-testid="stIconMaterial"]) {background: color-mix(in srgb, var(--surf) 60%, transparent) !important;
   border: 1px solid color-mix(in srgb, var(--acc) 45%, transparent); box-shadow: 0 0 22px -6px var(--acc), inset 0 0 14px -6px var(--acc) !important;
   backdrop-filter: blur(8px);}
.st-key-azioni button [data-testid="stIconMaterial"] {color: var(--acc) !important; text-shadow: 0 0 12px var(--acc);}
.stButton button[kind="primary"] {background: linear-gradient(90deg, var(--acc), var(--acc2)) !important; border: none !important;
   color: #fff !important; box-shadow: 0 10px 28px -12px var(--acc);}

/* sfondo con luci colorate (stile app bancaria) */
.stApp {background:
   radial-gradient(700px 360px at 0% -6%, color-mix(in srgb, var(--acc) 18%, transparent), transparent 65%),
   radial-gradient(600px 380px at 105% 6%, color-mix(in srgb, var(--acc2) 18%, transparent), transparent 65%),
   linear-gradient(color-mix(in srgb, var(--testo) 4%, transparent) 1px, transparent 1px),
   linear-gradient(90deg, color-mix(in srgb, var(--testo) 4%, transparent) 1px, transparent 1px),
   var(--bg) !important; background-size: auto, auto, 32px 32px, 32px 32px, auto !important; background-attachment: fixed !important;}
/* ogni pagina entra "a cascata": un elemento dopo l'altro */
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div {animation: entra .5s cubic-bezier(.2,.7,.2,1) both;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div:nth-child(2) {animation-delay: 90ms;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div:nth-child(3) {animation-delay: 135ms;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div:nth-child(4) {animation-delay: 180ms;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div:nth-child(5) {animation-delay: 225ms;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div:nth-child(6) {animation-delay: 270ms;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div:nth-child(7) {animation-delay: 315ms;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div:nth-child(8) {animation-delay: 360ms;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div:nth-child(9) {animation-delay: 405ms;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div:nth-child(10) {animation-delay: 450ms;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div:nth-child(11) {animation-delay: 495ms;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div:nth-child(12) {animation-delay: 540ms;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div:nth-child(13) {animation-delay: 585ms;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div:nth-child(14) {animation-delay: 630ms;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > div:nth-child(15) {animation-delay: 675ms;}
.stMainBlockContainer > div > [data-testid="stVerticalBlock"] > .st-key-navbar {animation: none;}
.st-key-navbar {backdrop-filter: blur(18px) saturate(1.4); background: color-mix(in srgb, var(--bg) 72%, transparent) !important;
   border-top: none !important; border-bottom: 1px solid color-mix(in srgb, var(--acc) 14%, transparent) !important;
   padding: calc(6px + env(safe-area-inset-top)) 8px 0 !important;}
.st-key-navbar button {min-height: 44px !important; border-radius: 0 !important; position: relative;}
.st-key-navbar button [data-testid="stIconMaterial"] {display: none !important;}
.st-key-navbar button p {font-size: .86rem !important; font-weight: 600 !important; letter-spacing: .01em; font-family: 'Space Grotesk', sans-serif !important;}
.st-key-navbar button[aria-checked="true"] {background: transparent !important;}
.st-key-navbar button[aria-checked="true"] p {color: var(--testo) !important;}
.st-key-navbar button[aria-checked="true"]::after {content: ""; position: absolute; left: 22%; right: 22%; bottom: 0; height: 2px;
   border-radius: 2px; background: linear-gradient(90deg, var(--acc), var(--acc2)); box-shadow: 0 0 12px var(--acc);
   animation: cresce .35s cubic-bezier(.2,.7,.2,1);}
.st-key-navbar button[aria-checked="true"] [data-testid="stIconMaterial"] {animation: salta .45s cubic-bezier(.3,1.6,.5,1);}
@keyframes salta {0% {transform: translateY(0) scale(1);} 40% {transform: translateY(-5px) scale(1.18);} 100% {transform: none;}}
.card, .lista-card, .mini, .stop, .sem, [class*="st-key-lista_"] {backdrop-filter: blur(6px);
   background: color-mix(in srgb, var(--surf) 88%, transparent) !important;}
.bot-card {position: relative; overflow: hidden;}
.bot-card:after {content: ""; position: absolute; inset: 0; border-radius: inherit; pointer-events: none;
   background: linear-gradient(110deg, transparent 30%, rgba(255,255,255,.10) 50%, transparent 70%);
   background-size: 250% 100%; animation: riflesso 4.5s ease-in-out infinite;}
@keyframes riflesso {0% {background-position: 150% 0;} 60%, 100% {background-position: -100% 0;}}

/* ===== NUOVO DESIGN HOME ===== */
.avatar {width: 48px; height: 48px; border-radius: 16px; display: flex; align-items: center; justify-content: center;
   background: linear-gradient(140deg, color-mix(in srgb, var(--acc) 40%, var(--surf)), color-mix(in srgb, var(--acc2) 40%, var(--surf)));
   box-shadow: 0 8px 24px -10px var(--acc);}
.data {font-size: .78rem; color: var(--muto); font-weight: 600; text-transform: capitalize; margin-bottom: -2px;}
.pill.viva {display: inline-flex; align-items: center; gap: 7px;}
.pill.viva i {width: 8px; height: 8px; border-radius: 50%; animation: respira 1.6s infinite;}
/* azioni rotonde in stile app bancaria */
.st-key-azioni {gap: 4px !important; margin: 10px 0 4px;}
.st-key-azioni [data-testid="stButton"] button {height: auto !important; background: transparent !important; border: none !important;
   box-shadow: none !important; padding: 2px 0 !important;}
.st-key-azioni button > div > span {flex-direction: column !important; align-items: center !important; gap: 6px !important;}
.st-key-azioni button span:has(> [data-testid="stIconMaterial"]) {width: 58px !important; height: 58px !important; border-radius: 50%;
   display: flex !important; align-items: center; justify-content: center; margin: 0 !important; flex: 0 0 58px;
   background: linear-gradient(140deg, var(--acc), var(--acc2)); box-shadow: 0 10px 22px -10px var(--acc);}
.st-key-azioni button [data-testid="stIconMaterial"] {font-size: 1.6rem !important; color: #fff !important; margin: 0 !important;
   width: auto !important; height: auto !important;}
.st-key-azioni button p {font-size: .78rem !important; color: var(--testo2) !important;}
/* tre numeri chiave */
.kpi {display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; margin: 12px 0 4px;}
.kpi > div {background: color-mix(in srgb, var(--surf) 88%, transparent); border: 1px solid var(--bordo); border-radius: 18px;
   padding: 11px 10px; animation: entra .5s cubic-bezier(.2,.7,.2,1) both;}
.kpi > div:nth-child(2) {animation-delay: .07s;} .kpi > div:nth-child(3) {animation-delay: .14s;}
.kic {display: inline-flex; width: 28px; height: 28px; border-radius: 9px; align-items: center; justify-content: center; font-weight: 800;}
.kv {font-size: 1.02rem; font-weight: 800; margin-top: 6px; white-space: nowrap;}
.kk {font-size: .7rem; color: var(--muto);}
/* carosello dei mercati */
.st-key-carosello {overflow-x: auto; overflow-y: hidden; gap: 10px !important; padding: 2px 2px 10px; scroll-snap-type: x mandatory;
   scrollbar-width: none; -webkit-overflow-scrolling: touch; margin: 0 -1rem; padding-left: 1rem !important; padding-right: 1rem !important;}
.st-key-carosello::-webkit-scrollbar {display: none;}
.st-key-carosello > div {flex: 0 0 140px !important; width: 140px !important; scroll-snap-align: start;}
.tile {border-radius: 20px; padding: 12px; height: 168px; position: relative; overflow: hidden;
   background: linear-gradient(160deg, color-mix(in srgb, var(--c) 18%, var(--surf)), var(--surf) 70%);
   border: 1px solid color-mix(in srgb, var(--c) 35%, var(--bordo));}
.tile .logo {width: 40px; height: 40px;}
.tile .tn {font-weight: 700; font-size: .85rem; color: var(--testo); margin: 8px 0 4px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis;}
.tile .tp {font-weight: 800; color: var(--testo); font-size: .95rem; margin-top: 2px;}
.tile .tv {font-weight: 700; font-size: .78rem;}
[class*="st-key-tap_c"] {border-top: none !important;}
/* il bot che "parla" */
.bot-card.grande {align-items: center; padding: 16px;}
.aureola {flex: 0 0 76px; height: 76px; border-radius: 50%; display: flex; align-items: center; justify-content: center;
   background: radial-gradient(circle, color-mix(in srgb, var(--acc) 35%, transparent), transparent 70%);}
.fumetto {position: relative; margin-top: 6px; padding: 10px 12px; border-radius: 16px; border-top-left-radius: 4px;
   background: color-mix(in srgb, var(--surf) 70%, transparent); color: var(--testo2); font-size: .9rem; line-height: 1.45;}
/* intestazioni di sezione più forti */
.sez h3 {font-size: 1.08rem !important; font-weight: 800 !important;}

/* barra stop → take profit delle operazioni */
.livelli {margin: 8px 0 2px;}
.livelli .bar {position: relative; height: 10px; border-radius: 99px;
   background: linear-gradient(90deg, var(--giu) 0%, color-mix(in srgb, var(--giu) 35%, var(--surf2)) 33%,
                               color-mix(in srgb, var(--su) 35%, var(--surf2)) 34%, var(--su) 100%);}
.livelli .ing {position: absolute; top: -4px; width: 2px; height: 18px; background: var(--testo2); border-radius: 2px;}
.livelli .ora {position: absolute; top: 50%; width: 16px; height: 16px; margin: -8px 0 0 -8px; border-radius: 50%;
   background: var(--testo); border: 3px solid var(--acc); box-shadow: 0 0 0 4px color-mix(in srgb, var(--acc) 25%, transparent);
   animation: scivola 1.1s cubic-bezier(.2,.7,.2,1) both;}
@keyframes scivola {from {left: var(--da);}}
.livelli .et {display: flex; justify-content: space-between; font-size: .72rem; color: var(--muto); margin-top: 6px;}
.op {background: color-mix(in srgb, var(--surf) 88%, transparent); border: 1px solid var(--bordo); border-radius: 20px;
     padding: 12px 14px; margin: 8px 0; animation: entra .45s cubic-bezier(.2,.7,.2,1) both;}
/* lezione dal vivo */
.passi {display: flex; gap: 6px; margin: 4px 0 12px;}
.passi i {flex: 1; height: 5px; border-radius: 99px; background: var(--surf2); transition: background .3s;}
.passi i.on {background: linear-gradient(90deg, var(--acc), var(--acc2));}
.lez-h {font-size: .78rem; font-weight: 700; color: var(--acc); text-transform: uppercase; letter-spacing: .06em;}
.lez-t {font-size: 1.35rem; font-weight: 800; color: var(--testo); margin: 2px 0 8px; letter-spacing: -.01em;}
.check {display: flex; gap: 10px; align-items: flex-start; padding: 9px 0; border-bottom: 1px solid var(--bordo);}
.check:last-child {border-bottom: none;}
.check b.ok {color: var(--su);} .check b.no {color: var(--giu);}
.check .ic {flex: 0 0 28px; height: 28px; border-radius: 50%; display: flex; align-items: center; justify-content: center;
   font-weight: 800; font-size: .85rem;}
.formula {font-size: 1.05rem; font-weight: 700; color: var(--testo); background: var(--surf2); border-radius: 14px;
   padding: 12px 14px; margin: 8px 0; text-align: center;}
.scen {display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin: 8px 0;}
.scen div {border-radius: 16px; padding: 12px; text-align: center;}
.scen .v {font-size: 1.25rem; font-weight: 800;}
[class*="st-key-lez_"] {position: relative;}
[class*="st-key-lez_"] [class*="st-key-apri_"] {position: absolute !important; inset: 0; z-index: 3;}
[class*="st-key-lez_"] [class*="st-key-apri_"] * {width: 100% !important; height: 100% !important;}
[class*="st-key-lez_"] [class*="st-key-apri_"] button {opacity: 0;}
[class*="st-key-lez_"] [data-testid="stMarkdownContainer"] {margin-bottom: 0 !important;}
.lezc {display: flex; gap: 12px; align-items: center; padding: 12px 14px; border-radius: 20px; margin: 6px 0;
   background: linear-gradient(120deg, color-mix(in srgb, var(--acc) 14%, var(--surf)), var(--surf)); border: 1px solid var(--bordo);}
.lezc .go {margin-left: auto; color: var(--acc); font-weight: 800; font-size: 1.2rem;}

/* animazioni: le schede entrano dolcemente, i pulsanti rispondono al tocco */
@keyframes entra {from {opacity: 0; transform: translateY(10px);} to {opacity: 1; transform: none;}}
@keyframes cresce {from {transform: scaleX(0);} to {transform: scaleX(1);}}
.card, .lista-card, .bot-card, .sem, .stop, .avviso, .mini, .saldo, .var, .chips, .prof {animation: entra .45s cubic-bezier(.2,.7,.2,1) both;}
.griglia2 .mini:nth-child(2) {animation-delay: .06s;} .griglia2 .mini:nth-child(3) {animation-delay: .12s;}
.griglia2 .mini:nth-child(4) {animation-delay: .18s;} .griglia2 .mini:nth-child(5) {animation-delay: .24s;}
.griglia2 .mini:nth-child(6) {animation-delay: .30s;}
.barra-ob {transform-origin: left; animation: cresce 1s cubic-bezier(.2,.7,.2,1) .2s both;}
.stButton button, [data-testid="stBaseButton-pills"], [data-testid="stBaseButton-pillsActive"] {transition: transform .12s, filter .12s;}
.stButton button:active {transform: scale(.96);}
[class*="st-key-tap_"]:active {background: var(--surf2); border-radius: 14px;}
.msg {animation: entra .35s ease-out both;}

/* "il professore spiega": riquadri di spiegazione, chiusi finché non servono */
[class*="st-key-prof_"] details {background: color-mix(in srgb, var(--acc) 7%, var(--surf)) !important;
     border: 1px dashed color-mix(in srgb, var(--acc) 45%, transparent) !important; border-radius: 16px !important;}
[class*="st-key-prof_"] summary p {font-size: .86rem !important; color: var(--acc) !important; font-weight: 600;}
[class*="st-key-prof_"] p, [class*="st-key-prof_"] li {font-size: .9rem; color: var(--testo2);}
.leg {display: inline-flex; align-items: center; gap: 6px; margin: 2px 12px 2px 0; font-size: .85rem; color: var(--testo2);}
.leg i {display: inline-block; width: 18px; height: 3px; border-radius: 2px;}
.leg i.tr {background: repeating-linear-gradient(90deg, var(--acc) 0 4px, transparent 4px 7px);}
</style>
""", unsafe_allow_html=True)


# ==============================================================================
# IL ROBOT (disegno originale: testa liscia, visiera scura, occhi luminosi)
# ==============================================================================
def robot(dim: int = 44, occhi: str = "#5ad1ff") -> str:
    return f"""<svg class="robot" width="{dim}" height="{dim}" viewBox="0 0 100 100" aria-hidden="true">
<defs><linearGradient id="rg" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#ffffff"/><stop offset="1" stop-color="#c3cad7"/></linearGradient>
<radialGradient id="rv" cx=".5" cy=".35" r=".75"><stop offset="0" stop-color="#22304a"/><stop offset="1" stop-color="#06080d"/></radialGradient></defs>
<rect x="39" y="82" width="22" height="12" rx="5" fill="#a5aebe"/>
<path d="M50 7 C77 7 87 26 87 46 C87 70 70 86 50 86 C30 86 13 70 13 46 C13 26 23 7 50 7 Z" fill="url(#rg)" stroke="#97a1b2" stroke-width="1.5"/>
<path d="M50 10 C40 10 33 13 29 18" stroke="#fff" stroke-width="3" fill="none" stroke-linecap="round" opacity=".9"/>
<path d="M23 38 C23 28 34 24 50 24 C66 24 77 28 77 38 L77 52 C77 60 66 64 50 64 C34 64 23 60 23 52 Z" fill="url(#rv)"/>
<ellipse class="luce" cx="38" cy="45" rx="11" ry="8" fill="{occhi}" opacity=".28"/><ellipse class="luce" cx="62" cy="45" rx="11" ry="8" fill="{occhi}" opacity=".28"/>
<g class="occhi"><ellipse cx="38" cy="45" rx="6" ry="4.5" fill="{occhi}"/><ellipse cx="62" cy="45" rx="6" ry="4.5" fill="{occhi}"/>
<circle cx="36" cy="43.5" r="1.4" fill="#fff"/><circle cx="60" cy="43.5" r="1.4" fill="#fff"/></g>
<path d="M41 74 Q50 78 59 74" stroke="#8a94a6" stroke-width="2.4" fill="none" stroke-linecap="round"/>
<circle cx="15" cy="48" r="4" fill="#d6dce6" stroke="#97a1b2"/><circle cx="85" cy="48" r="4" fill="#d6dce6" stroke="#97a1b2"/>
</svg>"""


# ==============================================================================
# FORMATI
# ==============================================================================
def num(x: float, dec: int = 2) -> str:
    return f"{x:,.{dec}f}".replace(",", "X").replace(".", ",").replace("X", ".")


def prezzo(p: float) -> str:
    return num(p, 4 if abs(p) < 10 else 2)


def quote(q: float) -> str:
    return num(q, 0 if q >= 100 else 2 if q >= 1 else 4)


def pct(x: float) -> str:
    return num(x, 2).rstrip("0").rstrip(",")


def euro_s(x: float) -> str:
    return f"{'+' if x >= 0 else '−'}{num(abs(x))} €"


# ==============================================================================
# DATI
# ==============================================================================
def _dati_demo(ticker: str) -> pd.DataFrame:
    rng = np.random.default_rng(sum(map(ord, ticker)))
    n = 1300
    idx = pd.bdate_range(end=pd.Timestamp.today().normalize(), periods=n)
    close = 100 * np.exp(np.cumsum(rng.normal(0.0007, 0.012, n)))
    op = np.r_[close[0], close[:-1]]
    hi = np.maximum(op, close) * (1 + rng.uniform(0, .008, n))
    lo = np.minimum(op, close) * (1 - rng.uniform(0, .008, n))
    return pd.DataFrame({"Open": op, "High": hi, "Low": lo, "Close": close}, index=idx)


@st.cache_data(ttl=1800, show_spinner=False)
def tutti_i_dati() -> dict:
    tickers = [t for t, _ in MERCATI.values()]
    if DEMO:
        return {t: _dati_demo(t) for t in tickers}
    try:
        return sentinella.scarica_tutti(tickers, periodo="5y")
    except Exception:
        return {}


@st.cache_data(ttl=1800, show_spinner=False)
def _scarica_singolo(ticker: str) -> pd.DataFrame:
    if DEMO:
        return _dati_demo(ticker)
    try:
        return sentinella.scarica_tutti([ticker], periodo="5y").get(ticker, pd.DataFrame())
    except Exception:
        return pd.DataFrame()


def dati_di(ticker: str) -> pd.DataFrame:
    d = tutti_i_dati().get(ticker)
    return d if d is not None else _scarica_singolo(ticker)


@st.cache_data(ttl=3600, show_spinner=False)
def cambio_eur(valuta: str) -> float:
    if valuta == "EUR":
        return 1.0
    if DEMO:
        return 1.08
    d = _scarica_singolo(f"EUR{valuta}=X")
    return float(d["Close"].iloc[-1]) if len(d) else 1.0


def prepara(d: pd.DataFrame) -> pd.DataFrame:
    return backtest.segnali_mercato(d).iloc[L.EMA_PERIODO:]


def categoria(ticker: str) -> str:
    if L.is_cripto(ticker):
        return "Cripto"
    if ticker.endswith("=X"):
        return "Valute"
    if ticker.endswith("=F"):
        return "Materie prime"
    if ticker.startswith("^") or ticker == "FTSEMIB.MI":
        return "Indici"
    return "Azioni"


@st.cache_data(ttl=1800, show_spinner=False)
def panoramica() -> list[dict]:
    righe = []
    for nome, (ticker, valuta) in MERCATI.items():
        d = tutti_i_dati().get(ticker)
        if d is None or len(d) < L.EMA_PERIODO + 20:
            continue
        v = L.valuta(L.aggiungi_indicatori(d))
        righe.append({"nome": nome, "ticker": ticker, "valuta": valuta, "colore": v["colore"], "close": v["close"],
                      "var": (d["Close"].iloc[-1] / d["Close"].iloc[-2] - 1) * 100, "cat": categoria(ticker),
                      "spark": d["Close"].iloc[-60:].tolist(), "rsi": v["rsi"]})
    return righe


@st.cache_data(ttl=120, show_spinner=False)
def memoria(nome_file: str = "stato_sentinella.json") -> dict | None:
    locale = os.environ.get("MEMORIA_BOT_DIR")
    try:
        if locale:
            with open(os.path.join(locale, nome_file), encoding="utf-8") as f:
                return json.load(f)
        with urllib.request.urlopen(URL_DATI + nome_file, timeout=10) as r:
            return json.loads(r.read().decode())
    except Exception:
        return None


@st.cache_data(ttl=1800, show_spinner=False)
def notizie_di(ticker: str) -> list[dict]:
    if DEMO:
        return [{"titolo": f"Titolo di prova {i} su {ticker}", "fonte": "Prova", "link": "", "data": pd.Timestamp.now() - pd.Timedelta(hours=3 * i)}
                for i in range(1, 4)]
    return eventi.notizie(ticker)


def html_notizie(lista: list[dict]) -> str:
    righe = ""
    for n in lista:
        quando = f"{pd.Timestamp(n['data']):%d/%m %H:%M}" if n.get("data") is not None else ""
        titolo = n["titolo"].replace("<", "&lt;")
        titolo = f'<a href="{n["link"]}" target="_blank" style="color:var(--testo);text-decoration:none">{titolo}</a>' if n.get("link") else titolo
        righe += (f'<div class="riga"><div class="r-c"><div class="r-t" style="white-space:normal;font-size:.9rem">{titolo}</div>'
                  f'<div class="r-s">{n.get("fonte", "")} · {quando}</div></div></div>')
    return f'<div class="lista-card">{righe}</div>'


@st.cache_data(ttl=12 * 3600, show_spinner=False)
def calcola_backtest(capitale: float) -> dict:
    tickers = [t for t, _ in MERCATI.values()]
    dati = {t: _dati_demo(t) for t in tickers} if DEMO else sentinella.scarica_tutti(tickers, periodo="5y")
    r = backtest.esegui(dati, capitale, PIANO)
    r["mercati"] = len(dati)
    return r


# ==============================================================================
# STATO DELL'APP E NAVIGAZIONE
# ==============================================================================
ss = st.session_state
ss.setdefault("capitale", float(PIANO.get("capitale", 1000)))
ss.setdefault("rischio", float(PIANO.get("rischio_per_operazione", 1.0)))
ss.setdefault("aperto", None)
ss.setdefault("chat", [])
ss.setdefault("pagina", "home")
PAGINE = {"home": "Home", "mercati": "Mercati", "chat": "Bot", "impara": "Impara", "altro": "Altro"}


def vai(pagina: str, mercato: tuple | None = None):
    ss.pagina = ss.barra = pagina
    if mercato is not None:
        ss.aperto = mercato


def da_barra():
    ss.pagina = ss.barra
    ss.lezione = None
    if ss.barra == "mercati":
        ss.aperto = None


# ==============================================================================
# PEZZI GRAFICI
# ==============================================================================
COLORI_LOGO = ["#4c7dff", "#7a5cff", "#18b47b", "#e8961c", "#ec5b8d", "#14a7bb", "#f07a32", "#6f9c2f"]


def logo(nome: str, colore_sem: str | None = None) -> str:
    iniz = "".join(w[0] for w in re.sub(r"[^A-Za-z0-9 ]", " ", nome).split()[:2]).upper() or "?"
    c = COLORI_LOGO[int(hashlib.md5(nome.encode()).hexdigest(), 16) % len(COLORI_LOGO)]
    pallino = f'<i style="background:{colore_sem}"></i>' if colore_sem else ""
    return f'<div class="logo" style="background:{c}">{iniz[:2]}{pallino}</div>'


def spark(valori: list[float], w: int = 58, h: int = 26) -> str:
    v = np.array(valori, dtype=float)
    y = h - 2 - (v - v.min()) / ((v.max() - v.min()) or 1) * (h - 4)
    x = np.linspace(1, w - 1, len(v))
    col = T["su"] if v[-1] >= v[0] else T["giu"]
    pts = " ".join(f"{a:.1f},{b:.1f}" for a, b in zip(x, y))
    return (f'<svg width="{w}" height="{h}" viewBox="0 0 {w} {h}" style="flex:0 0 auto"><polyline points="{pts}" '
            f'fill="none" stroke="{col}" stroke-width="1.8" stroke-linejoin="round"/></svg>')


def grafico_linea(serie: pd.Series, altezza: int = 220, base: float | None = None) -> go.Figure:
    col = T["su"] if serie.iloc[-1] >= (base if base is not None else serie.iloc[0]) else T["giu"]
    fig = go.Figure(go.Scatter(x=serie.index, y=serie.values, mode="lines", line=dict(color=col, width=2.4),
                               fill="tozeroy", fillcolor=col + ("26" if SCURO else "1c"), hovertemplate="%{y:,.2f}<extra></extra>"))
    lo, hi = float(serie.min()), float(serie.max())
    if base is not None:
        fig.add_hline(y=base, line=dict(color=T["muto"], width=1, dash="dot"))
        lo, hi = min(lo, base), max(hi, base)
    pad = max((hi - lo) * .15, abs(hi) * .002)
    fig.update_layout(height=altezza, margin=dict(l=0, r=0, t=4, b=0), paper_bgcolor="rgba(0,0,0,0)",
                      plot_bgcolor="rgba(0,0,0,0)", showlegend=False, hovermode="x unified", separators=",.",
                      font=dict(color=T["muto"], size=11), dragmode=False)
    fig.update_xaxes(visible=False)
    fig.update_yaxes(visible=False, range=[lo - pad, hi + pad])
    return fig


def testata(titolo: str, destra: str = ""):
    st.markdown(f'<div class="top"><div class="top-l"><h1>{titolo}</h1></div>{destra}</div>', unsafe_allow_html=True)


def sezione(titolo: str, destra: str = ""):
    st.markdown(f'<div class="sez"><h3>{titolo}</h3><span>{destra}</span></div>', unsafe_allow_html=True)


def hero_conto(reale: float, diff: float, partenza: float, valori: list[float], perc: float, oggi: float = 0.0, aperte: int = 0):
    """Scheda del conto stile app bancaria: il numero 'conta' fino al saldo e la linea si disegna da sinistra."""
    su = diff >= 0
    col = T["su"] if su else T["giu"]
    v = valori[-160:] if len(valori) >= 2 else [partenza, reale]
    lo, hi = min(min(v), partenza), max(max(v), partenza)
    pad = (hi - lo) * .12 or 1
    lo, hi = lo - pad, hi + pad
    W, H = 360, 120
    xs = [i * W / (len(v) - 1) for i in range(len(v))]
    ys = [H - (y - lo) / (hi - lo) * H for y in v]
    linea = " ".join(f"{'M' if i == 0 else 'L'}{x:.1f},{y:.1f}" for i, (x, y) in enumerate(zip(xs, ys)))
    area = linea + f" L{W},{H} L0,{H} Z"
    yb = H - (partenza - lo) / (hi - lo) * H
    testo2, muto = T["testo2"], T["muto"]
    html = f"""
<style>
@import url('https://fonts.googleapis.com/css2?family=Inter:wght@400;600;700&family=Space+Grotesk:wght@600;700&display=swap');
*{{box-sizing:border-box;margin:0;font-family:Inter,system-ui,sans-serif}}
body{{background:transparent}}
.h{{position:relative;overflow:hidden;border-radius:26px;padding:18px 18px 8px;color:{T['testo']};
   background:linear-gradient(160deg,color-mix(in srgb,{T['surf']} 85%,transparent),color-mix(in srgb,{T['bg']} 80%,transparent));
   border:1px solid color-mix(in srgb,{T['acc']} 30%,transparent);
   box-shadow:0 12px 40px -18px {T['acc']};animation:in .6s cubic-bezier(.2,.7,.2,1) both}}
.h:before{{content:"";position:absolute;inset:-40%;background:radial-gradient(circle at 30% 30%,rgba(255,255,255,.18),transparent 40%);
   animation:luce 7s ease-in-out infinite}}
.b1,.b2,.b3{{position:absolute;border-radius:50%;filter:blur(28px);opacity:.55;pointer-events:none}}
.b1{{width:180px;height:180px;background:{T['acc']};top:-90px;right:-60px;opacity:.35;animation:vaga 9s ease-in-out infinite}}
.b2{{width:150px;height:150px;background:{T['acc2']};bottom:-70px;left:-50px;opacity:.35;animation:vaga 11s ease-in-out infinite reverse}}
.b3{{width:110px;height:110px;background:{col};top:40%;left:45%;opacity:.25;animation:vaga 13s ease-in-out infinite}}
@keyframes vaga{{0%,100%{{transform:translate(0,0) scale(1)}}50%{{transform:translate(-25px,18px) scale(1.15)}}}}
.chips{{display:flex;gap:6px;margin-top:10px;position:relative;flex-wrap:wrap}}
.chips span{{font-size:12px;font-weight:600;padding:5px 10px;border-radius:99px;background:rgba(255,255,255,.12);color:{T['testo']};
   backdrop-filter:blur(6px)}}
@keyframes luce{{0%,100%{{transform:translate(-10%,-10%)}}50%{{transform:translate(15%,10%)}}}}
@keyframes in{{from{{opacity:0;transform:translateY(14px) scale(.98)}}to{{opacity:1;transform:none}}}}
.k{{font-size:13px;color:{testo2};display:flex;justify-content:space-between;align-items:center;position:relative}}
.chip{{font-size:11px;font-weight:700;padding:4px 9px;border-radius:99px;background:rgba(255,255,255,.14);color:{T['testo']}}}
.n{{font-size:46px;font-weight:700;letter-spacing:-2px;margin:6px 0 2px;position:relative;font-family:'Space Grotesk',Inter,sans-serif}}
.n small{{font-size:22px;color:{muto};font-weight:700}}
.d{{font-size:14px;font-weight:700;color:{col};position:relative}}
.d span{{display:inline-block;padding:3px 9px;border-radius:99px;background:color-mix(in srgb,{col} 18%,transparent);margin-left:6px}}
svg{{display:block;width:100%;height:130px;margin-top:10px;position:relative}}
.l{{fill:none;stroke:{col};stroke-width:2.6;stroke-linejoin:round;stroke-linecap:round;stroke-dasharray:2000;stroke-dashoffset:2000;
   animation:disegna 1.6s cubic-bezier(.3,.7,.2,1) .25s forwards;filter:drop-shadow(0 0 6px {col})}}
.a{{fill:url(#g);opacity:0;animation:appari 1s ease .9s forwards}}
.p{{fill:{col};opacity:0;animation:appari .4s ease 1.7s forwards}}
.p2{{fill:{col};opacity:.35;transform-origin:{xs[-1]:.1f}px {ys[-1]:.1f}px;animation:pulsa 1.8s ease-out 1.8s infinite}}
@keyframes disegna{{to{{stroke-dashoffset:0}}}} @keyframes appari{{to{{opacity:1}}}}
@keyframes pulsa{{0%{{transform:scale(1);opacity:.45}}100%{{transform:scale(3.2);opacity:0}}}}
.leg{{display:flex;justify-content:space-between;font-size:11px;color:{muto};padding:2px 2px 6px;position:relative}}
</style>
<div class="h"><span class="b1"></span><span class="b2"></span><span class="b3"></span>
  <div class="k">Conto Demo · Capital.com <span class="chip">● Demo</span></div>
  <div class="n"><span id="int">0</span><small>,<span id="dec">00</span> €</small></div>
  <div class="d">{'▲' if su else '▼'} {num(abs(diff))} € dal bot<span>{'+' if su else '−'}{num(abs(perc))}%</span></div>
  <div class="chips"><span>Oggi {'+' if oggi >= 0 else '−'}{num(abs(oggi))} €</span><span>{aperte} operazioni aperte</span></div>
  <svg viewBox="0 0 {W} {H}" preserveAspectRatio="none">
    <defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{col}" stop-opacity=".35"/>
      <stop offset="1" stop-color="{col}" stop-opacity="0"/></linearGradient></defs>
    <line x1="0" x2="{W}" y1="{yb:.1f}" y2="{yb:.1f}" stroke="{muto}" stroke-width="1" stroke-dasharray="4 5"/>
    <path class="a" d="{area}"/><path class="l" d="{linea}"/>
    <circle class="p2" cx="{xs[-1]:.1f}" cy="{ys[-1]:.1f}" r="4"/><circle class="p" cx="{xs[-1]:.1f}" cy="{ys[-1]:.1f}" r="4"/>
  </svg>
  <div class="leg"><span>– – partenza {num(partenza, 0)} €</span><span>adesso</span></div>
</div>
<script>
const fine={reale:.2f}, inizio=fine*0.985, t0=performance.now(), dur=1200;
const f=n=>Math.floor(n).toLocaleString('it-IT');
function passo(t){{const k=Math.min(1,(t-t0)/dur), e=1-Math.pow(1-k,3), v=inizio+(fine-inizio)*e;
  document.getElementById('int').textContent=f(v);
  document.getElementById('dec').textContent=String(Math.round((v%1)*100)).padStart(2,'0').slice(0,2);
  if(k<1)requestAnimationFrame(passo);}}
requestAnimationFrame(passo);
</script>"""
    components.html(html, height=360)


def barra_livelli(stop: float, tp: float, ingresso: float, ora: float) -> str:
    """Barra da stop loss (sinistra, rosso) a take profit (destra, verde): dove sta il prezzo adesso."""
    if not (stop and tp and tp > stop):
        return ""
    pos = lambda x: max(0.0, min(100.0, (x - stop) / (tp - stop) * 100))
    return (f'<div class="livelli"><div class="bar"><span class="ing" style="left:{pos(ingresso):.1f}%"></span>'
            f'<span class="ora" style="left:{pos(ora):.1f}%;--da:{pos(ingresso):.1f}%"></span></div>'
            f'<div class="et"><span>🛑 stop {prezzo(stop)}</span><span>ingresso {prezzo(ingresso)}</span><span>🎯 {prezzo(tp)}</span></div></div>')


def ticker_di(p: dict) -> str | None:
    """Da una posizione di Capital.com al simbolo del mercato."""
    if p.get("ticker"):
        return p["ticker"]
    for t, e in capital.EPIC.items():
        if e == p.get("epic"):
            return t
    nome = str(p.get("nome", "")).lower()
    for n, (t, _) in MERCATI.items():
        chiave = L.nome_capital(t, n).lower().split()[0]
        if len(chiave) > 2 and (chiave in nome or n.lower().split()[0] in nome):
            return t
    return None


def lezioni_di(m: dict | None) -> list[dict]:
    """Le lezioni salvate dal bot + quelle ricostruite per le operazioni aperte prima che esistessero."""
    m = m or {}
    lez = [dict(x) for x in (m.get("lezioni") or [])]
    gia = {(x.get("ticker"), round(float(x.get("livello") or 0), 2)) for x in lez}
    aperte = {a.get("epic"): a for a in (m.get("aperte") or {}).values()}
    for p in m.get("posizioni") or []:
        t = ticker_di(p)
        if not t or (t, round(float(p.get("livello") or 0), 2)) in gia:
            continue
        lez.append({"id": f"pos_{p.get('epic')}", "nome": next((n for n, (tk, _) in MERCATI.items() if tk == t), p.get("nome")),
                    "ticker": t, "ora": (aperte.get(p.get("epic")) or {}).get("aperta"), "livello": p.get("livello"),
                    "stop": p.get("stop"), "tp": p.get("tp"), "size": p.get("size"), "ricostruita": True})
    # stato attuale di ogni lezione: aperta (con il guadagno di adesso) o chiusa (con il risultato)
    pos_per_ticker = {}
    for p in m.get("posizioni") or []:
        pos_per_ticker.setdefault(ticker_di(p), p)
    for x in lez:
        p = pos_per_ticker.get(x.get("ticker"))
        if p and abs(float(p.get("livello") or 0) - float(x.get("livello") or 0)) < 1e-6 * max(1, float(x.get("livello") or 1)) * 1000:
            x["upl"], x["bid"] = p.get("upl"), p.get("bid")
    return sorted(lez, key=lambda x: str(x.get("ora") or ""), reverse=True)


def giudizio(v: dict, s: dict, evento: str | None, bot_qui: bool) -> tuple[str, str, str, list, list]:
    """Il parere del bot su un acquisto oggi: (emoji, titolo, colore, motivi a favore, motivi contro)."""
    pro, contro = [], []
    sopra = (v["close"] / v["ema"] - 1) * 100
    (pro if v["close"] > v["ema"] else contro).append(
        f"Trend {'positivo' if v['close'] > v['ema'] else 'negativo'}: prezzo {'sopra' if sopra > 0 else 'sotto'} la EMA 200 del {num(abs(sopra), 1)}%.")
    if L.RSI_MIN <= v["rsi"] <= L.RSI_MAX:
        pro.append(f"RSI {v['rsi']:.0f}: il prezzo ha fatto una pausa, è il momento che il bot cerca.")
    elif v["rsi"] >= L.RSI_TIRATO:
        contro.append(f"RSI {v['rsi']:.0f}: è salito tanto e in fretta, spesso poi ritraccia. Comprare ora è inseguire.")
    elif v["rsi"] < L.RSI_MIN:
        contro.append(f"RSI {v['rsi']:.0f}: sta ancora cadendo forte, non è una semplice pausa.")
    else:
        contro.append(f"RSI {v['rsi']:.0f}: nessuna pausa in corso, l'ingresso sarebbe lontano dallo stop.")
    if s["trend"] == "incerto":
        contro.append("Il prezzo è troppo vicino alla EMA 200: lì i segnali sono spesso falsi.")
    if evento:
        contro.append(f"📅 {evento[:1].upper() + evento[1:]}.")
    if s["vol"] == "alta":
        contro.append("Volatilità alta: se entri, rischia la metà del solito (0,5%).")
    if bot_qui:
        contro.append("Il bot ha già un'operazione aperta qui: aprirne un'altra raddoppia il rischio sullo stesso mercato.")
    if v["colore"] == "ROSSO":
        return "⛔", "Da evitare oggi", T["giu"], pro, contro
    if v["colore"] == "VERDE" and not evento and not bot_qui:
        pro.append("Tutte le regole del semaforo sono rispettate.")
        return "👍", "Buona occasione secondo le regole", T["su"], pro, contro
    return "✋", "Meglio aspettare", SEMAFORO["GIALLO"], pro, contro


def apri_lezione(i: str):
    ss.lezione, ss.passo_lez = i, 0


def professore(chiave: str, testo: str, titolo: str = "Come si legge"):
    """Spiegazione 'da professore', chiusa finché non serve."""
    with st.container(key=f"prof_{chiave}"):
        with st.expander(f":material/school: {titolo}"):
            st.markdown(testo, unsafe_allow_html=True)


def legenda(*voci: tuple[str, str]) -> str:
    """voci: (stile css della linea, testo)."""
    return '<div style="margin:2px 0 6px">' + "".join(f'<span class="leg"><i style="{c}"></i>{t}</span>' if not c.startswith(".")
                                                      else f'<span class="leg"><i class="{c[1:]}"></i>{t}</span>' for c, t in voci) + "</div>"


def card(html: str):
    st.markdown(f'<div class="card">{html}</div>', unsafe_allow_html=True)


def occhi_bot(m: dict | None, ric: dict | None) -> str:
    """Occhi verdi se il bot è in guadagno, rossi se in perdita, gialli se fermo o in pausa, azzurri all'inizio."""
    etichetta, col, _ = stato_bot(m, ric)
    if col != SEMAFORO["VERDE"]:
        return "#f5c542" if col == SEMAFORO["GIALLO"] else "#ff6b6b"
    storia = (m or {}).get("storia") or []
    cap0 = float((m or {}).get("capitale_piano") or PIANO.get("capitale", 0))
    diff = float(storia[-1][1]) - cap0 if storia else 0
    return "#3ee39a" if diff > 0.5 else "#ff6b6b" if diff < -0.5 else "#5ad1ff"


def stato_bot(m: dict | None, ric: dict | None) -> tuple[str, str, str]:
    """(etichetta, colore, frase) dello stato del bot."""
    if not m:
        return "In avvio", SEMAFORO["GIALLO"], "Sto preparando la mia memoria: torno tra poco."
    try:
        ultimo = pd.Timestamp(m["ultimo_giro"])
        ultimo = ultimo.tz_localize("Europe/Rome") if ultimo.tzinfo is None else ultimo
        fermo = (pd.Timestamp.now(tz="Europe/Rome") - ultimo).total_seconds() > 75 * 60
    except Exception:
        fermo = True
    if fermo:
        return "Fermo?", SEMAFORO["ROSSO"], "Non do notizie da più di un'ora: il motore potrebbe essersi fermato."
    if m.get("modalita") == "pausa":
        return "In pausa", SEMAFORO["GIALLO"], "Sono in pausa: guardo i mercati ma non apro operazioni. Scrivi /riprendi su Telegram."
    vinc = (ric or {}).get("vincitrice")
    if m.get("modalita") == "automatica" and vinc:
        return "Opero sul Demo", SEMAFORO["VERDE"], "Opero con la regola promossa dalla ricerca della settimana."
    if m.get("modalita") == "automatica" and PIANO.get("palestra"):
        return "Palestra sul Demo", SEMAFORO["VERDE"], ("Opero sul Demo la strategia di base: ogni operazione è un esperimento "
                                                         "per studiare il mercato dal vivo.")
    if m.get("modalita") == "automatica":
        return "Osservo", SEMAFORO["GIALLO"], "Guardo i mercati senza operare: la ricerca non trova un vantaggio affidabile."
    return "Solo avvisi", SEMAFORO["GIALLO"], "Ti mando gli avvisi su Telegram: gli ordini li metti tu."


# ==============================================================================
# HOME
# ==============================================================================
def schermata_home():
    m, ric = memoria(), memoria("ricerca_esito.json")
    if ss.get("lezione"):
        return pagina_lezione(m)
    etichetta, col, frase = stato_bot(m, ric)
    occhi = occhi_bot(m, ric)
    adesso = pd.Timestamp.now(tz="Europe/Rome")
    saluto = "Buongiorno" if 5 <= adesso.hour < 13 else "Buon pomeriggio" if adesso.hour < 18 else "Buonasera"
    giorni = ["lunedì", "martedì", "mercoledì", "giovedì", "venerdì", "sabato", "domenica"]
    mesi = ["gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno", "luglio", "agosto", "settembre", "ottobre", "novembre", "dicembre"]
    st.markdown(f'<div class="top"><div class="top-l"><div class="avatar">{robot(38, occhi)}</div><div><div class="data">'
                f'{giorni[adesso.weekday()]} {adesso.day} {mesi[adesso.month - 1]}</div><h1>{saluto}</h1></div></div>'
                f'<span class="pill viva"><i style="background:{col}"></i>{etichetta}</span></div>',
                unsafe_allow_html=True)
    cap0 = float((m or {}).get("capitale_piano") or PIANO.get("capitale", 0))
    # solo i punti del piano attuale (prima c'era il vecchio piano da 500 €)
    storia = [x for x in (m or {}).get("storia") or [] if not cap0 or abs(float(x[1]) - cap0) < cap0 * .5]
    attuale = float(storia[-1][1]) if storia else cap0
    diff = attuale - cap0
    # saldo vero del conto Demo = saldo all'avvio del piano + quello che ha fatto il bot da allora
    base = ((m or {}).get("obiettivo_traccia") or {}).get("base")
    reale = float(base) + diff if base else attuale
    partenza = float(base) if base else cap0
    valori = [float(x[1]) - cap0 + partenza for x in storia]
    ieri = [float(x[1]) for x in storia if pd.Timestamp(x[0]) <= pd.Timestamp.now(tz="Europe/Rome") - pd.Timedelta(hours=24)]
    oggi = attuale - (ieri[-1] if ieri else (float(storia[0][1]) if storia else attuale))
    n_aperte = len((m or {}).get("posizioni") or []) + len((m or {}).get("posizioni_trend") or [])
    hero_conto(reale, diff, partenza, valori, diff / partenza * 100 if partenza else 0, oggi, n_aperte)
    if True:
        professore("home_grafico", f"""
- Il **numero grande** è il saldo vero del conto Demo, lo stesso che vedi su Capital.com.
- "**dal bot**" è quanto ha fatto il bot da quando lavora (da {num(float(base or cap0))} €): le operazioni fatte a mano prima non sono sue.
- La **linea** è il conto nel tempo, misurato a ogni giro del bot (ogni 30 minuti). **Verde** se oggi sei sopra la partenza, **rossa** se sotto.
  Il **puntino che pulsa** è il valore di adesso.
- La **linea tratteggiata** è il punto di partenza del piano ({num(float(base or cap0), 0)} €): tutto quello che sta sopra è guadagno, sotto è perdita.
- Le piccole onde sono normali: le posizioni aperte salgono e scendono ogni giorno. Conta la direzione su settimane, non sulle ore.
""", "Come si legge il grafico del conto")

    if (m or {}).get("tensione"):
        st.markdown(f'<div class="avviso" style="--c:{T["giu"]}"><span class="ic">🌩️</span><div class="r-c"><div class="r-t">Mercati in tensione</div>'
                    f'<div class="r-s" style="white-space:normal">L\'indice della paura (VIX) è a {num(float(m.get("vix") or 0), 1)}: '
                    f'guerre, crisi o notizie forti muovono i prezzi più del solito.</div></div></div>', unsafe_allow_html=True)

    # notifica: l'ultima operazione aperta o chiusa nelle ultime 48 ore
    for d in reversed((m or {}).get("decisioni") or []):
        if not d["decisione"].startswith("Operazione "):
            continue
        quando = pd.Timestamp(d["ora"])
        quando = quando.tz_localize("Europe/Rome") if quando.tzinfo is None else quando
        if (pd.Timestamp.now(tz="Europe/Rome") - quando).total_seconds() < 48 * 3600:
            c = T["giu"] if d.get("icona") == "❌" else T["su"] if d.get("icona") == "✅" else T["acc"]
            st.markdown(f'<div class="avviso" style="--c:{c}"><span class="ic">{d.get("icona", "🔔")}</span><div class="r-c">'
                        f'<div class="r-t">{d["mercato"]} · {d["decisione"].lower()}</div><div class="r-s" style="white-space:normal">'
                        f'{d["motivo"]} · {quando:%d/%m %H:%M}</div></div></div>', unsafe_allow_html=True)
        break

    lez_tutte = lezioni_di(m)
    with st.container(key="azioni", horizontal=True, wrap=False):
        st.button("Chiedi", icon=":material/forum:", on_click=vai, args=("chat",), width="stretch")
        st.button("Mercati", icon=":material/candlestick_chart:", on_click=vai, args=("mercati",), width="stretch")
        if lez_tutte:
            st.button("Lezione", icon=":material/play_lesson:", on_click=apri_lezione, args=(lez_tutte[0]["id"],), width="stretch")
        else:
            st.button("Piano", icon=":material/flag:", on_click=vai, args=("altro",), width="stretch")
        st.button("Impara", icon=":material/school:", on_click=vai, args=("impara",), width="stretch")

    # tre numeri chiave
    pos_all = ((m or {}).get("posizioni") or []) + ((m or {}).get("posizioni_trend") or [])
    in_corso = sum(float(p.get("upl") or 0) for p in pos_all)
    costo_notte = abs(float(((m or {}).get("costi_notte") or {}).get("totale") or 0))
    verdi = sum(1 for r_ in panoramica() if r_["colore"] == "VERDE")
    st.markdown('<div class="kpi">' + "".join(
        f'<div><span class="kic" style="background:{c}22;color:{c}">{ic}</span><div class="kv" style="color:{cv}">{v_}</div><div class="kk">{k}</div></div>'
        for ic, c, v_, cv, k in [("◎", T["acc"], euro_s(in_corso), T["su"] if in_corso >= 0 else T["giu"], "in corso"),
                                 ("●", T["su"], str(verdi), T["testo"], "semafori verdi"),
                                 ("☾", SEMAFORO["GIALLO"], f"{num(costo_notte, 0)} €", T["testo"], "costi notturni")]) + "</div>",
                unsafe_allow_html=True)

    # i mercati di oggi, da scorrere col dito
    righe_m = sorted(panoramica(), key=lambda r_: ({"VERDE": 0, "GIALLO": 1, "ROSSO": 2}[r_["colore"]], -abs(r_["var"])))[:10]
    if righe_m:
        sezione("I mercati oggi", "scorri →")
        with st.container(key="carosello", horizontal=True, wrap=False):
            for r_ in righe_m:
                k = re.sub(r"[^A-Za-z0-9]", "", r_["ticker"])
                with st.container(key=f"tap_c{k}"):
                    su = r_["var"] >= 0
                    st.markdown(f'<div class="tile" style="--c:{SEMAFORO[r_["colore"]]}">{logo(r_["nome"], SEMAFORO[r_["colore"]])}'
                                f'<div class="tn">{r_["nome"]}</div>{spark(r_["spark"], 116, 34)}'
                                f'<div class="tp">{prezzo(r_["close"])}</div><div class="tv" style="color:{T["su"] if su else T["giu"]}">'
                                f'{"+" if su else "−"}{num(abs(r_["var"]))}%</div></div>', unsafe_allow_html=True)
                    st.button(r_["nome"], key=f"btn_c{k}", on_click=vai, args=("mercati", (r_["nome"], r_["ticker"])))

    st.markdown(f'<div class="bot-card grande"><div class="aureola">{robot(64, occhi)}</div><div style="flex:1;min-width:0">'
                f'<div class="n">Sentinella <span class="dot" style="background:{col}"></span><span class="nota">{etichetta}</span></div>'
                f'<div class="fumetto">{frase}</div></div></div>', unsafe_allow_html=True)
    st.button("Parla con il bot", icon=":material/chat_bubble:", on_click=vai, args=("chat",), width="stretch", type="primary")
    professore("home_bot", """
Il bot lavora **da solo sul conto Demo** con due strategie separate:

1. **Palestra** — operazioni brevi (giorni o settimane). Entra quando il semaforo di un mercato diventa **verde**,
   con **stop loss** a 2 ATR sotto l'ingresso (perdita massima circa l'1% del conto) e **take profit** al doppio
   (guadagno circa il 2%). Se dopo 60 giorni di borsa non è successo niente, chiude comunque.
2. **Trend mensile** — portafoglio lento con 50.000 € dedicati. Il primo giorno di ogni mese tiene i mercati che salgono
   da 6 mesi e lascia gli altri. Anche qui ogni posizione ha stop loss e take profit.

Ogni 30 minuti controlla 83 mercati, salva tutto nella sua memoria e ti scrive su Telegram quando succede qualcosa.
Lo fermi con **/stop** e lo fai ripartire con **/riprendi**.
""", "Come lavora il bot")

    ob = float((m or {}).get("obiettivo") or PIANO.get("obiettivo", 0) or 0)
    if ob > cap0:
        q = max(0.0, min(1.0, (attuale - cap0) / (ob - cap0)))
        perc = (ob / cap0 - 1) * 100
        ob = float(base) * ob / cap0 if base else ob             # in soldi veri: stessa percentuale dal saldo di partenza
        card(f'<div style="display:flex;justify-content:space-between"><span class="t">Obiettivo +{perc:.0f}%</span>'
             f'<span class="nota">{num(ob, 0)} €</span></div>'
             f'<div style="height:8px;border-radius:99px;background:var(--surf2);margin:10px 0 6px;overflow:hidden">'
             f'<div class="barra-ob" style="width:{max(q * 100, 2):.1f}%;height:100%;background:linear-gradient(90deg,var(--acc),var(--acc2))"></div></div>'
             f'<div class="nota">{q * 100:.0f}% del percorso · Palestra sul conto Demo</div>')

    pos = (m or {}).get("posizioni") or []
    # lezioni dal vivo: ogni operazione del bot spiegata passo per passo
    lez = lezioni_di(m)
    sezione("📚 Lezioni dal vivo", f"{len(lez)} operazioni del bot")
    if not lez:
        card('<div class="txt">Quando il bot apre un\'operazione, qui compare la sua lezione: perché adesso, dove mette lo stop, '
             'quanto compra e dove incassa. Ti arriva anche su Telegram.</div>')
    for x in lez[:6]:
        stato_txt = (f'chiusa · {euro_s(float(x["esito"]))}' if x.get("esito") is not None else
                     "chiusa" if x.get("chiusa") else f'in corso · {euro_s(float(x.get("upl") or 0))}')
        quando = f"{pd.Timestamp(x['ora']):%d/%m}" if x.get("ora") else ""
        with st.container(key=f"lez_{re.sub(r'[^A-Za-z0-9]', '', str(x['id']))}"):
            st.markdown(f'<div class="lezc">{logo(x.get("nome") or "")}<div class="r-c"><div class="r-t">{x.get("nome")}</div>'
                        f'<div class="r-s">{quando} · {stato_txt}</div></div><span class="go">Impara ›</span></div>', unsafe_allow_html=True)
            st.button("Apri", key=f"apri_{re.sub(r'[^A-Za-z0-9]', '', str(x['id']))}", on_click=apri_lezione, args=(x["id"],))

    sezione("Operazioni aperte", str(len(pos)))
    if not pos:
        card('<div class="txt">Nessuna operazione aperta. Il bot entra quando un semaforo diventa verde.</div>')
    else:
        for p in pos:
            upl = float(p.get("upl") or 0)
            liv, sl, tp_ = float(p.get("livello") or 0), float(p.get("stop") or 0), float(p.get("tp") or 0)
            ora_p = float(p.get("bid") or liv)
            st.markdown(f'<div class="op"><div class="riga" style="border:none;padding:0">{logo(p.get("nome") or "")}<div class="r-c">'
                        f'<div class="r-t">{p.get("nome")}</div><div class="r-s">{quote(float(p.get("size") or 0))} a {prezzo(liv)} · ora {prezzo(ora_p)}</div></div>'
                        f'<div class="r-d"><div class="r-p" style="color:{T["su"] if upl >= 0 else T["giu"]}">{euro_s(upl)}</div></div></div>'
                        f'{barra_livelli(sl, tp_, liv, ora_p)}</div>', unsafe_allow_html=True)
        professore("barra", """
La barra va dallo **stop loss** (a sinistra, rosso) al **take profit** (a destra, verde). La lineetta è il prezzo d'**ingresso**,
il **pallino** è il prezzo di adesso. Più il pallino va a destra, più l'operazione si avvicina a incassare;
se arriva in fondo a sinistra, lo stop la chiude con la perdita decisa all'inizio.
""", "Come si legge la barra")

    # le operazioni aperte a mano dall'utente (il bot non le tocca)
    manuali = (m or {}).get("posizioni_manuali") or []
    if manuali:
        sezione("Le tue operazioni", f"{len(manuali)} aperte da te")
        for p in manuali:
            upl = float(p.get("upl") or 0)
            liv, sl, tp_ = float(p.get("livello") or 0), float(p.get("stop") or 0), float(p.get("tp") or 0)
            ora_p = float(p.get("bid") or liv)
            avviso = ("" if sl and tp_ else f'<div class="warn">⚠️ Manca {"lo stop loss" if not sl else "il take profit"}: '
                      'impostalo subito (Impara → Guide pratiche).</div>')
            st.markdown(f'<div class="op"><div class="riga" style="border:none;padding:0">{logo(p.get("nome") or "")}<div class="r-c">'
                        f'<div class="r-t">{p.get("nome")}</div><div class="r-s">tua · {quote(float(p.get("size") or 0))} a {prezzo(liv)}</div></div>'
                        f'<div class="r-d"><div class="r-p" style="color:{T["su"] if upl >= 0 else T["giu"]}">{euro_s(upl)}</div></div></div>'
                        f'{barra_livelli(sl, tp_, liv, ora_p)}{avviso}</div>', unsafe_allow_html=True)

    # confronto con e senza CFD: le commissioni notturne pagate finora
    cn = (m or {}).get("costi_notte") or {}
    if cn.get("dal") is not None or cn.get("totale"):
        costo = abs(float(cn.get("totale") or 0))
        senza = diff + costo
        peggiori = sorted((cn.get("per_strumento") or {}).items(), key=lambda x: x[1])[:3]
        sezione("Con e senza CFD", f"dal {pd.Timestamp(cn['dal']):%d/%m}" if cn.get("dal") else "")
        card(f'<div class="griglia2" style="margin:0"><div class="mini"><div class="k">Con i CFD (com\'è)</div>'
             f'<div class="v" style="color:{T["su"] if diff >= 0 else T["giu"]}">{euro_s(diff)}</div><div class="s">risultato del bot</div></div>'
             f'<div class="mini"><div class="k">Con ETF / azioni vere</div><div class="v" style="color:{T["su"] if senza >= 0 else T["giu"]}">'
             f'{euro_s(senza)}</div><div class="s">senza commissioni notturne</div></div></div>'
             f'<div class="txt" style="margin-top:8px">Commissioni notturne pagate: <b>{num(costo)} €</b>'
             + (" · le più care: " + ", ".join(f"{n} {num(abs(v))} €" for n, v in peggiori) if peggiori else "") + '</div>'
             '<div class="nota">Con un CFD le posizioni sono comprate "a prestito" e ogni notte si pagano gli interessi; '
             'con ETF o azioni vere no. Le tasse sui guadagni (26%) qui non sono contate.</div>')
        professore("cfd", """
- **CFD** (quello che usa Capital.com): non compri davvero l'azione, scommetti sul suo prezzo con soldi "prestati" dal broker.
  Ogni notte in cui la posizione resta aperta paghi gli interessi su quel prestito: circa il **9% l'anno** del valore.
- **ETF / azioni vere**: i soldi sono tuoi, niente prestito e quindi niente commissioni notturne.
- La casella di destra mostra il risultato del bot **come se** avesse usato titoli veri. Più la differenza cresce,
  più i CFD ti stanno costando. Per le strategie lente (trend mensile) la differenza diventa grande.
""", "Che differenza c'è tra CFD e azioni vere?")

    # trend mensile: il portafoglio lento
    tr, pt = (m or {}).get("trend") or {}, (m or {}).get("posizioni_trend") or []
    if PIANO.get("trend_mensile", {}).get("attivo"):
        upl = sum(float(p.get("upl") or 0) for p in pt)
        sezione("Trend mensile", f"{len(pt)} mercati · si ribilancia a inizio mese")
        if not pt:
            card('<div class="txt">Al primo giro il bot compra i mercati in trend da 6 mesi con i '
                 f'{num(float(PIANO["trend_mensile"].get("capitale", 0)), 0)} € dedicati, poi li rivede una volta al mese.</div>')
        else:
            pesi = tr.get("obiettivo") or {}
            nomi = {t: n for n, (t, _) in MERCATI.items()}
            top = sorted(pesi.items(), key=lambda x: -x[1])[:5]
            card(f'<div style="display:flex;justify-content:space-between;align-items:baseline"><span class="t">Risultato in corso</span>'
                 f'<span class="r-p" style="color:{T["su"] if upl >= 0 else T["giu"]}">{euro_s(upl)}</span></div>'
                 '<div class="chips" style="margin-top:8px">' + "".join(f'<span class="chip">{nomi.get(t, t)} {w * 100:.0f}%</span>' for t, w in top)
                 + '</div>' + (f'<div class="warn">{sum(1 for p in pt if not p.get("stop") or not p.get("tp"))} posizioni ancora senza '
                               'stop o take profit: il bot li mette al prossimo giro.</div>'
                               if any(not p.get("stop") or not p.get("tp") for p in pt if "stop" in p) else '')
                 + '<div class="nota">Esperimento sul Demo: con i CFD si pagano le commissioni notturne, '
                 'con ETF o azioni vere no.</div>')
        professore("trend", """
- **Cosa fa**: il primo giorno di ogni mese guarda quanto è salito ogni mercato negli **ultimi 6 mesi**. Tiene solo quelli in salita.
- **Le percentuali** nelle etichette sono la parte dei 50.000 € messa su quel mercato: di più sui mercati **calmi**,
  di meno su quelli **agitati** (cripto, gas…), così ognuno pesa sul rischio più o meno allo stesso modo.
- **Quando esce**: a inizio mese se il trend si è girato, oppure prima se tocca lo **stop** (paracadute) o il **take profit**.
- **Perché**: nei test su 10 anni è stata l'unica idea con un vantaggio solido (con ETF veri circa +10-12% l'anno,
  con discese intorno al −20%). Con i CFD le commissioni notturne se ne mangiano quasi tutto.
""", "Come funziona il trend mensile")

    decisioni = list(reversed((m or {}).get("decisioni") or []))[:8]
    sezione("Attività", "le decisioni del bot")
    professore("attivita", """
✅ operazione aperta · 🏁 chiusa (stop o take profit) · ❌ chiusa in perdita · ⏸️ segnale visto ma non aperto (il motivo è scritto accanto)
· 🔬 semaforo verde solo studiato · ⏳ chiusa per tempo scaduto · 📅 ribilanciamento del trend · 🌩️ mercati in tensione · ⛔ limite di perdita raggiunto
""", "Cosa vogliono dire le icone")
    if not decisioni:
        card('<div class="txt">Qui vedrai ogni decisione del bot: segnali visti, operazioni aperte o saltate, e il motivo.</div>')
    else:
        righe = ""
        for d in decisioni:
            t = pd.Timestamp(d["ora"])
            righe += (f'<div class="riga"><div class="logo" style="background:var(--surf2);color:var(--testo);font-size:1rem">'
                      f'{d.get("icona", "•")}</div><div class="r-c"><div class="r-t">{d["mercato"]}</div>'
                      f'<div class="r-s" style="white-space:normal">{d["decisione"]} · {d["motivo"]}</div></div>'
                      f'<div class="r-d"><div class="r-s">{t:%d/%m}</div><div class="r-s">{t:%H:%M}</div></div></div>')
        st.markdown(f'<div class="lista-card">{righe}</div>', unsafe_allow_html=True)


# ==============================================================================
# LEZIONE DAL VIVO (un'operazione vera del bot, spiegata passo per passo)
# ==============================================================================
def pagina_lezione(m: dict | None):
    lez = {x["id"]: x for x in lezioni_di(m)}
    x = lez.get(ss.lezione)
    st.button("‹ Home", key="indietro_lez", on_click=lambda: ss.update(lezione=None))
    if not x:
        st.info("Questa lezione non è più disponibile.")
        return
    t, nome = x["ticker"], x.get("nome") or x["ticker"]
    d = dati_di(t)
    if d is None or len(d) < L.EMA_PERIODO + 50:
        st.error("Non riesco a caricare i prezzi di questo mercato.")
        return
    df = prepara(d)
    entrata = pd.Timestamp(x["ora"]).tz_localize(None) if x.get("ora") and pd.Timestamp(x["ora"]).tzinfo is None else \
        (pd.Timestamp(x["ora"]).tz_convert(None) if x.get("ora") else df.index[-1])
    prima = df[df.index <= entrata.normalize()]
    riga = prima.iloc[-1] if len(prima) else df.iloc[-1]
    rsi_ieri = float(prima["RSI"].iloc[-2]) if len(prima) > 1 else float(riga["RSI"])
    close0, ema0 = float(x.get("close") or riga["Close"]), float(x.get("ema") or riga["EMA200"])
    rsi0, atr0 = float(x.get("rsi") or riga["RSI"]), float(x.get("atr") or riga["ATR"])
    liv, sl, tp_ = float(x["livello"]), float(x.get("stop") or 0), float(x.get("tp") or 0)
    size = float(x.get("size") or 0)
    dist = liv - sl if sl else 2 * atr0
    valuta = MERCATI.get(nome, (None, x.get("valuta") or "USD"))[1] or "USD"
    cambio = cambio_eur(valuta)
    rischio = float(x.get("rischio_eur") or size * dist / cambio)
    ora_p = float(x.get("bid") or df["Close"].iloc[-1])

    PASSI = ["Il segnale", "Perché adesso", "Lo stop loss", "Quanto comprare", "Dove incassare", "Su Capital.com", "Com'è andata"]
    n = ss.get("passo_lez", 0)
    st.markdown(f'<div style="display:flex;align-items:center;gap:12px;margin:4px 0 10px">{logo(nome)}<div><div class="r-t">{nome}</div>'
                f'<div class="r-s">Lezione dal vivo · operazione del {entrata:%d/%m/%Y}</div></div></div>'
                '<div class="passi">' + "".join(f'<i class="{"on" if i <= n else ""}"></i>' for i in range(len(PASSI))) + "</div>"
                f'<div class="lez-h">Passo {n + 1} di {len(PASSI)}</div><div class="lez-t">{PASSI[n]}</div>', unsafe_allow_html=True)

    def grafico_lezione(giorni: int, linee: bool):
        serie = df["Close"][df.index >= entrata - pd.Timedelta(days=giorni)]
        fig = grafico_linea(serie, 230)
        ema = df["EMA200"][serie.index]
        fig.add_trace(go.Scatter(x=ema.index, y=ema.values, mode="lines", line=dict(color=T["acc"], width=1.4, dash="dot"),
                                 hovertemplate="EMA 200 %{y:,.2f}<extra></extra>"))
        lo, hi = float(min(serie.min(), ema.min())), float(max(serie.max(), ema.max()))
        fig.add_vline(x=entrata, line=dict(color=T["testo2"], width=1, dash="dot"))
        if linee:
            for y, c, e in ((liv, T["muto"], "ingresso"), (sl, T["giu"], "stop"), (tp_, T["su"], "take profit")):
                if y:
                    fig.add_hline(y=y, line=dict(color=c, width=1.3, dash="dash"), annotation_text=f"{e} {prezzo(y)}",
                                  annotation_position="top left", annotation_font=dict(color=c, size=11))
                    lo, hi = min(lo, y), max(hi, y)
        fig.update_yaxes(range=[lo - (hi - lo) * .08, hi + (hi - lo) * .08])
        st.plotly_chart(fig, width="stretch", config={"displayModeBar": False})

    if n == 0:
        grafico_lezione(200, False)
        card(f'<div class="txt">Il <b>{entrata:%d/%m}</b> il semaforo di <b>{nome}</b> è diventato <b style="color:{T["su"]}">verde</b>. '
             f'La linea verticale tratteggiata è quel giorno. Il bot l\'ha visto al suo giro di controllo e ha aperto un acquisto '
             f'a <b>{prezzo(liv)}</b>.</div><div class="nota" style="margin-top:6px">Il bot non indovina il futuro: segue regole '
             'scritte prima, le stesse provate su 3 anni di dati. In questa lezione vediamo quali.</div>')
    elif n == 1:
        sopra = (close0 / ema0 - 1) * 100
        dist_atr = (close0 - ema0) / atr0 if atr0 else 0
        voci = [
            (close0 > ema0, "Trend positivo", f"Il prezzo ({prezzo(close0)}) era sopra la EMA 200 ({prezzo(ema0)}) del {num(sopra, 1)}%: "
                                               "la direzione di fondo era al rialzo. Si compra solo così."),
            (dist_atr >= L.DIST_MIN_EMA_ATR, "Abbastanza lontano dalla media",
             f"Distanza dalla EMA: {num(dist_atr, 1)} volte l'ATR (serve almeno {num(L.DIST_MIN_EMA_ATR, 0)}). Troppo vicino = trend incerto."),
            (L.RSI_MIN <= rsi0 <= L.RSI_MAX, "Una pausa nel trend", f"RSI a {rsi0:.0f}: tra {L.RSI_MIN} e {L.RSI_MAX} vuol dire che il prezzo "
                                                                  "aveva rifiatato, senza crollare."),
            (rsi0 > rsi_ieri, "La pausa stava finendo", f"RSI salito da {rsi_ieri:.0f} a {rsi0:.0f}: i compratori stavano tornando."),
            (True, "Rischio sotto controllo", f"Al massimo l'1% del conto su questa operazione, e meno di "
                                               f"{PIANO.get('max_posizioni_aperte', 10)} operazioni aperte insieme."),
        ]
        card("".join(f'<div class="check"><div class="ic" style="background:color-mix(in srgb,{T["su"] if ok else T["giu"]} 18%,transparent);'
                     f'color:{T["su"] if ok else T["giu"]}">{"✓" if ok else "✕"}</div><div class="txt"><b class="{"ok" if ok else "no"}">{tit}</b>'
                     f'<br>{spieg}</div></div>' for ok, tit, spieg in voci))
        st.markdown('<div class="nota">Quando <b>tutte</b> le spunte sono verdi il semaforo è verde. Se ne manca una, si aspetta.</div>',
                    unsafe_allow_html=True)
    elif n == 2:
        grafico_lezione(90, True)
        card(f'<div class="txt">Lo <b>stop loss</b> è a <b style="color:{T["giu"]}">{prezzo(sl)}</b>, cioè <b>{prezzo(dist)}</b> sotto l\'ingresso.'
             f'</div><div class="formula">2 × ATR = 2 × {prezzo(atr0)} ≈ {prezzo(dist)}</div>'
             f'<div class="txt">L\'<b>ATR</b> è quanto si muove {nome} in una giornata normale ({prezzo(atr0)}). Mettendo lo stop a due giornate '
             'normali di distanza, il "rumore" quotidiano non lo tocca; se il prezzo scende fin lì, vuol dire che l\'idea era sbagliata e '
             'si esce con una perdita piccola e decisa prima.</div>')
    elif n == 3:
        cap = float(PIANO.get("capitale", 100000))
        card(f'<div class="txt">La quantità <b>non</b> si sceglie a sentimento: si parte da quanto si accetta di perdere.</div>'
             f'<div class="formula">rischio = 1% di {num(cap, 0)} € ≈ {num(rischio, 0)} €</div>'
             f'<div class="formula">quantità = rischio ÷ distanza dello stop<br>= {num(rischio * cambio, 0)} {"€" if valuta == "EUR" else "$"} '
             f'÷ {prezzo(dist)} ≈ <span style="color:{T["acc"]}">{quote(size)}</span></div>'
             '<div class="txt">Così, se lo stop scatta, la perdita è sempre circa l\'1% del conto, qualunque sia il mercato. '
             'Stop più lontano = meno quote; stop più vicino = più quote.</div>')
    elif n == 4:
        guad = rischio * L.RR
        card(f'<div class="txt">Il <b>take profit</b> è a <b style="color:{T["su"]}">{prezzo(tp_)}</b>: il doppio della distanza dello stop, sopra l\'ingresso.</div>'
             f'<div class="scen"><div style="background:color-mix(in srgb,{T["giu"]} 14%,transparent)"><div class="nota">Se va male</div>'
             f'<div class="v" style="color:{T["giu"]}">−{num(rischio, 0)} €</div><div class="nota">tocca lo stop</div></div>'
             f'<div style="background:color-mix(in srgb,{T["su"]} 14%,transparent)"><div class="nota">Se va bene</div>'
             f'<div class="v" style="color:{T["su"]}">+{num(guad, 0)} €</div><div class="nota">tocca il take profit</div></div></div>'
             '<div class="txt">Guadagnando il doppio di quanto si rischia, basta vincere <b>circa 1 volta su 3</b> per non perdere. '
             'Per questo il bot non chiude appena è in positivo: lascia arrivare il prezzo al take profit.</div>')
    elif n == 5:
        dec = 4 if liv < 10 else 2
        passi = [("Cerca", f"<b>{L.nome_capital(t, nome)}</b> e tocca <b>Compra</b>"),
                 ("Quantità (Contratti)", f"<b>{quote(size)}</b>"),
                 ("Stop-loss", f"ON → <b>Livello di prezzo</b> {prezzo(sl)} (oppure distanza {num(dist, dec)})"),
                 ("Take profit", f"ON → <b>Livello di prezzo</b> {prezzo(tp_)}"),
                 ("Controlla", "che in alto ci sia scritto <b>Demo</b>, poi conferma")]
        card('<div class="txt" style="margin-bottom:6px">Così avresti aperto tu la stessa operazione:</div>'
             + "".join(f'<div class="passo"><div class="num">{i}</div><div class="txt"><b>{a}</b><br>{b}</div></div>'
                       for i, (a, b) in enumerate(passi, 1)))
        st.markdown('<div class="nota">Su questa operazione il bot ha già fatto tutto: non aprirne una uguale a mano, '
                    'altrimenti i conti si mescolano.</div>', unsafe_allow_html=True)
    else:
        if x.get("esito") is not None or x.get("chiusa"):
            e = float(x.get("esito") or 0)
            card(f'<div class="txt">Operazione <b>chiusa</b> il {pd.Timestamp(x["chiusa"]):%d/%m} con <b style="color:{T["su"] if e >= 0 else T["giu"]}">'
                 f'{euro_s(e)}</b>.</div><div class="nota" style="margin-top:6px">'
                 + ("È arrivata al take profit: le regole hanno funzionato." if e > 0 else
                    "Lo stop ha fatto il suo lavoro: perdita piccola e decisa prima. Fa parte del gioco: conta il risultato su tante operazioni.")
                 + '</div>')
        else:
            upl = float(x.get("upl") or 0)
            card(f'<div class="txt">L\'operazione è <b>ancora aperta</b>: adesso {euro_s(upl)}.</div>{barra_livelli(sl, tp_, liv, ora_p)}')
            grafico_lezione(60, True)
        st.markdown('<div class="lez-h" style="margin-top:14px">Mettiti alla prova</div>', unsafe_allow_html=True)
        meta = (sl + liv) / 2
        risposta = st.radio(f"Il prezzo scende a {prezzo(meta)}. Cosa fa il bot?",
                            ["Chiude subito per non perdere altro", "Non fa niente: lo stop è più in basso",
                             "Compra ancora per abbassare il prezzo medio"], index=None, key=f"quiz_{x['id']}")
        if risposta:
            if risposta.startswith("Non fa niente"):
                st.success("Esatto! Lo stop è a " + prezzo(sl) + ": finché il prezzo non arriva lì, l'operazione resta aperta. "
                           "Le oscillazioni in mezzo sono normali.")
            else:
                st.error("No: il bot segue il piano deciso prima. Esce solo allo stop (" + prezzo(sl) + ") o al take profit ("
                         + prezzo(tp_) + "). Chiudere a metà o comprare ancora sono due errori classici.")

    c1, c2 = st.columns(2)
    if n > 0:
        c1.button("‹ Indietro", width="stretch", key="navlez_prec", on_click=lambda: ss.update(passo_lez=n - 1))
    if n < len(PASSI) - 1:
        c2.button("Avanti ›", type="primary", width="stretch", key="navlez_succ", on_click=lambda: ss.update(passo_lez=n + 1))
    else:
        c2.button("Fine ✓", type="primary", width="stretch", key="navlez_fine", on_click=lambda: ss.update(lezione=None))


# ==============================================================================
# MERCATI
# ==============================================================================
def schermata_mercati():
    if ss.aperto:
        return dettaglio_mercato(*ss.aperto)
    testata("Mercati", '<span class="pill">giornaliero</span>')
    with st.spinner("Carico i mercati…"):
        righe = panoramica()
    if not righe:
        st.error("Non riesco a scaricare i prezzi in questo momento. Riprova tra qualche minuto.")
        return
    with st.form("cerca", border=False):
        sim = st.text_input("Cerca un altro simbolo", placeholder="Cerca un simbolo: ENI.MI, TSLA, ETH-USD…", label_visibility="collapsed")
        if st.form_submit_button("Analizza", icon=":material/search:", width="stretch") and sim.strip():
            ss.aperto = (sim.strip().upper(), sim.strip().upper())
            st.rerun()
    n = {c: sum(r["colore"] == c for r in righe) for c in SEMAFORO}
    st.markdown('<div class="griglia2" style="grid-template-columns:repeat(3,1fr)">' + "".join(
        f'<div class="mini"><div class="k">{lab}</div><div class="v" style="color:{SEMAFORO[c]}">{n[c]}</div></div>'
        for c, lab in (("VERDE", "🟢 Verdi"), ("GIALLO", "🟡 Gialli"), ("ROSSO", "🔴 Rossi"))) + "</div>", unsafe_allow_html=True)
    filtro = st.pills("Categoria", ["Tutti", "Indici", "Azioni", "Materie prime", "Valute", "Cripto"], default="Tutti",
                      key="cat", label_visibility="collapsed") or "Tutti"
    ordine = {"VERDE": 0, "GIALLO": 1, "ROSSO": 2}
    vis = sorted([r for r in righe if filtro == "Tutti" or r["cat"] == filtro], key=lambda r: (ordine[r["colore"]], r["nome"]))
    st.markdown('<div class="avviso" style="--c:var(--acc)"><span class="ic">🤖</span><div class="txt"><b>Vuoi aprire un\'operazione?</b> '
                'Tocca un mercato: il bot ti dice se è buona oggi e come impostarla su Capital.com, con stop e take profit.</div></div>',
                unsafe_allow_html=True)
    professore("lista", """
- **Pallino sul logo** = semaforo del mercato: 🟢 verde = occasione di acquisto secondo le regole, 🟡 giallo = aspettare,
  🔴 rosso = trend negativo, non si compra.
- **RSI** = quanto il prezzo è "tirato": sotto 30 è sceso tanto, sopra 70 è salito tanto. Le occasioni migliori sono tra 30 e 45
  quando il trend è positivo.
- **Mini grafico** = ultimi 60 giorni (verde se sale, rosso se scende). A destra il prezzo e la variazione di oggi.
- Tocca un mercato per vedere grafico, tutor, stop loss consigliato e i passi su Capital.com.
""", "Come si legge questa lista")
    with st.container(key="lista_mercati"):
        for r in vis:
            k = re.sub(r"[^A-Za-z0-9]", "", r["ticker"])
            with st.container(key=f"tap_{k}"):
                su = r["var"] >= 0
                st.markdown(f'<div class="riga">{logo(r["nome"], SEMAFORO[r["colore"]])}<div class="r-c"><div class="r-t">{r["nome"]}</div>'
                            f'<div class="r-s">{r["cat"]} · RSI {r["rsi"]:.0f}</div></div>{spark(r["spark"])}'
                            f'<div class="r-d"><div class="r-p">{prezzo(r["close"])}</div>'
                            f'<div class="r-v" style="color:{T["su"] if su else T["giu"]}">{"+" if su else "−"}{num(abs(r["var"]))}%</div></div></div>',
                            unsafe_allow_html=True)
                st.button(r["nome"], key=f"btn_{k}", on_click=vai, args=("mercati", (r["nome"], r["ticker"])))


@st.dialog("Conferma l'operazione")
def conferma_ordine(nome: str, ticker: str, distanza: float, rischio_pct: float, cambio: float):
    """Apre davvero un acquisto sul conto DEMO, sempre con stop loss e take profit. È un'operazione TUA: il bot non la tocca."""
    try:
        br = capital.CapitalDemo()
        br.accedi()
        m_ = br.trova(ticker, nome)
    except capital.CapitalErrore as e:
        st.error(f"Non riesco a collegarmi a Capital.com: {str(e)[:150]}")
        return
    if not m_:
        st.error("Non trovo questo strumento su Capital.com.")
        return
    if not m_["aperto"]:
        st.warning("In questo momento il mercato è chiuso su Capital.com. Riprova in orario di borsa.")
        return
    cambio = 1.0 if m_["valuta"] == "EUR" else cambio
    ingresso = m_["offer"]
    distanza = max(distanza, m_["min_distanza_stop"] or 0)
    rischio_eur = ss.capitale * rischio_pct / 100
    size = min(capital.arrotonda_size(rischio_eur * cambio / distanza, m_["passo"]), m_["max_size"])
    if size < m_["min_size"]:
        st.error(f"La quantità minima di Capital.com ({quote(m_['min_size'])}) farebbe rischiare più di quanto hai scelto.")
        return
    dec = 5 if ingresso < 10 else 2
    stop, tp = round(ingresso - distanza, dec), round(ingresso + L.RR * distanza, dec)
    st.markdown(f'<div class="txt">Compri <b>{quote(size)}</b> di <b>{m_["nome"]}</b> a circa <b>{prezzo(ingresso)}</b> sul conto <b>Demo</b>.</div>'
                f'{barra_livelli(stop, tp, ingresso, ingresso)}'
                f'<div class="scen"><div style="background:color-mix(in srgb,{T["giu"]} 14%,transparent)"><div class="nota">Se va male</div>'
                f'<div class="v" style="color:{T["giu"]}">−{num(size * distanza / cambio, 0)} €</div></div>'
                f'<div style="background:color-mix(in srgb,{T["su"]} 14%,transparent)"><div class="nota">Se va bene</div>'
                f'<div class="v" style="color:{T["su"]}">+{num(size * distanza * L.RR / cambio, 0)} €</div></div></div>'
                '<div class="nota">Stop loss e take profit vengono impostati insieme all\'ordine. La trovi poi in Home → Le tue operazioni.</div>',
                unsafe_allow_html=True)
    if st.button("Conferma e apri", type="primary", width="stretch"):
        try:
            esito = br.compra(m_["epic"], size, stop=stop, tp=tp)
        except capital.CapitalErrore as e:
            st.error(f"Capital.com ha rifiutato l'ordine: {str(e)[:150]}")
            return
        st.success(f"Fatto! Operazione aperta a {prezzo(float(esito.get('livello') or ingresso))}. "
                   "Al prossimo giro del bot (entro 30 minuti) la vedi in Home → Le tue operazioni.")
        st.balloons()


def dettaglio_mercato(nome: str, ticker: str):
    st.button("‹ Mercati", key="indietro", on_click=lambda: ss.update(aperto=None))
    d = dati_di(ticker)
    if d is None or len(d) < L.EMA_PERIODO + 50:
        st.error(f"Non trovo abbastanza dati per {ticker}.")
        return
    df = prepara(d)
    v = L.valuta(df)
    valuta = MERCATI.get(nome, (None, "USD"))[1] or "USD"
    sim = {"USD": "$", "EUR": "€"}.get(valuta, valuta + " ")
    var = (df["Close"].iloc[-1] / df["Close"].iloc[-2] - 1) * 100
    st.markdown(f'<div style="display:flex;align-items:center;gap:12px;margin:6px 0 10px">{logo(nome, SEMAFORO[v["colore"]])}'
                f'<div><div class="r-t" style="font-size:1.1rem">{nome}</div><div class="r-s">{L.nome_capital(ticker, nome)} su Capital.com</div></div></div>'
                f'<div class="saldo" style="font-size:2.2rem">{sim}{prezzo(v["close"])}</div>'
                f'<div class="var" style="color:{T["su"] if var >= 0 else T["giu"]}">{"▲" if var >= 0 else "▼"} {num(abs(var))}% oggi</div>',
                unsafe_allow_html=True)
    s_g = coach.analizza(df)
    ev_g = eventi.evento_vicino(ticker, pd.Timestamp.now().date())
    mem_g = memoria() or {}
    bot_qui = any(ticker_di(p) == ticker for p in (mem_g.get("posizioni") or []))
    emo, titolo, colg, pro, contro = giudizio(v, s_g, ev_g, bot_qui)
    st.markdown(f'<div class="card" style="border:1.5px solid {colg};background:linear-gradient(135deg,color-mix(in srgb,{colg} 16%,var(--surf)),var(--surf))!important">'
                f'<div style="display:flex;align-items:center;gap:10px">{robot(40)}<div><div class="nota">Vuoi comprare? Il bot dice:</div>'
                f'<div style="font-size:1.25rem;font-weight:800;color:{colg}">{emo} {titolo}</div></div></div>'
                + (f'<ul class="ul si" style="margin-top:6px">' + "".join(f"<li>{x}</li>" for x in pro) + "</ul>" if pro else "")
                + (f'<ul class="ul no">' + "".join(f"<li>{x}</li>" for x in contro) + "</ul>" if contro else "")
                + '<div class="nota" style="margin-top:6px">' + ("Scorri giù: ti dico come impostarla su Capital.com, con i numeri."
                   if emo == "👍" else "Più giù trovi comunque come la imposteresti, per allenarti.")
                + ' Il bot oggi è in "palestra": le regole non garantiscono di vincere.</div></div>', unsafe_allow_html=True)
    periodo = st.segmented_control("Periodo", ["1M", "3M", "6M", "1A", "3A"], default="6M", required=True, key=f"per_{ticker}",
                                   label_visibility="collapsed", width="stretch")
    giorni = {"1M": 31, "3M": 92, "6M": 183, "1A": 365, "3A": 1095}[periodo]
    serie = df["Close"][df.index >= df.index[-1] - pd.Timedelta(days=giorni)]
    fig = grafico_linea(serie, 230)
    ema = df["EMA200"][serie.index]
    fig.add_trace(go.Scatter(x=ema.index, y=ema.values, mode="lines", line=dict(color=T["acc"], width=1.4, dash="dot"),
                             hovertemplate="EMA 200 %{y:,.2f}<extra></extra>"))
    lo, hi = float(min(serie.min(), ema.min())), float(max(serie.max(), ema.max()))
    # se il bot ha un'operazione aperta su questo mercato, la disegno: ingresso, stop loss, take profit
    mem = memoria() or {}
    epic = capital.EPIC.get(ticker, "")
    nome_cap = L.nome_capital(ticker, nome).lower()
    mie = [p for p in (mem.get("posizioni") or []) + (mem.get("posizioni_trend") or [])
           if p.get("livello") and (p.get("epic") == epic or nome_cap.split()[0] in str(p.get("nome", "")).lower())]
    for p in mie[:2]:
        for y, colore, etichetta in ((p.get("livello"), T["muto"], "ingresso"), (p.get("stop"), T["giu"], "stop loss"),
                                     (p.get("tp"), T["su"], "take profit")):
            if y:
                fig.add_hline(y=float(y), line=dict(color=colore, width=1.2, dash="dash"),
                              annotation_text=f"{etichetta} {prezzo(float(y))}", annotation_position="top left",
                              annotation_font=dict(color=colore, size=11))
                lo, hi = min(lo, float(y)), max(hi, float(y))
    fig.update_yaxes(range=[lo - (hi - lo) * .1, hi + (hi - lo) * .1])
    st.plotly_chart(fig, width="stretch", config={"displayModeBar": False})
    st.markdown(legenda(("background:" + (T["su"] if serie.iloc[-1] >= serie.iloc[0] else T["giu"]), "prezzo"), (".tr", "EMA 200"))
                + ("".join(f'<div class="avviso" style="--c:{T["acc"]}"><span class="ic">🤖</span><div class="txt"><b>Il bot ha un\'operazione '
                           f'aperta qui</b>: {quote(float(p.get("size") or 0))} a {prezzo(float(p["livello"]))} · stop {prezzo(float(p.get("stop") or 0))}'
                           f' · take profit {prezzo(float(p.get("tp") or 0))} · ora {euro_s(float(p.get("upl") or 0))}. Le linee tratteggiate '
                           'sul grafico sono questi livelli.</div></div>' for p in mie[:2])), unsafe_allow_html=True)
    st.button(f"Chiedi al bot di {nome}", icon=":material/smart_toy:", width="stretch", key="chiedi_mercato",
              on_click=lambda: (ss.update(domanda=f"Analizza {nome}"), vai("chat")))
    professore("grafico_" + ticker, f"""
- La **linea colorata** è il prezzo di chiusura di ogni giorno nel periodo scelto (1M = un mese … 3A = tre anni).
  È **verde** se nel periodo è salito, **rossa** se è sceso.
- La **linea blu tratteggiata** è la **EMA 200**: la media dei prezzi degli ultimi 200 giorni circa, cioè la direzione di fondo.
  Prezzo **sopra** = trend positivo (qui si può comprare), **sotto** = trend negativo (il semaforo è rosso).
- Ora il prezzo è {"sopra" if v["close"] > v["ema"] else "sotto"} la EMA 200 del {num(abs(v["close"] / v["ema"] - 1) * 100, 1)}%.
- Se il bot ha un'operazione aperta qui, vedi anche le linee di **ingresso**, **stop loss** (rossa) e **take profit** (verde).
- Tieni premuto sul grafico per leggere il prezzo di un giorno preciso.
""", "Come si legge il grafico")

    col = SEMAFORO[v["colore"]]
    st.markdown(f'<div class="sem" style="border-color:{col}"><span class="dot" style="background:{col};width:14px;height:14px;flex:0 0 14px"></span>'
                f'<div><b style="color:{col}">Semaforo {v["colore"].lower()}</b><div class="txt">{v["sintesi"]}</div></div></div>',
                unsafe_allow_html=True)
    st.markdown('<div class="griglia2">' + "".join(
        f'<div class="mini"><div class="k">{k}</div><div class="v">{val}</div><div class="s">{s}</div></div>'
        for k, val, s in [("RSI", f"{v['rsi']:.0f}", "il momento"), ("ATR", num(v["atr"], 4 if v["close"] < 10 else 2), "movimento al giorno"),
                          ("EMA 200", prezzo(v["ema"]), "il trend"), ("Dalla EMA", f"{(v['close'] / v['ema'] - 1) * 100:+.1f}%".replace(".", ","), "distanza")])
                + "</div>", unsafe_allow_html=True)
    rsi_txt = ("molto basso: il prezzo è sceso tanto, potrebbe essere un crollo più che una pausa" if v["rsi"] < L.RSI_MIN else
               "nella zona buona: il prezzo ha fatto una pausa" if v["rsi"] <= L.RSI_MAX else
               "alto: il prezzo è salito tanto, meglio non inseguirlo" if v["rsi"] >= L.RSI_TIRATO else "neutro: né pausa né eccesso")
    professore("numeri_" + ticker, f"""
- **RSI {v['rsi']:.0f}** → {rsi_txt}. Il bot cerca un RSI tra {L.RSI_MIN} e {L.RSI_MAX} che **risale**, in un trend positivo.
- **ATR {num(v['atr'], 4 if v['close'] < 10 else 2)}** → in una giornata normale questo mercato si muove di circa questa cifra.
  Lo stop si mette a 2 ATR, cioè fuori dal "rumore" di due giornate normali.
- **EMA 200 {prezzo(v['ema'])}** → la direzione di fondo (vedi il grafico).
- **Dalla EMA** → quanto il prezzo è lontano dalla sua media. Se è troppo vicino (meno di 1 ATR) il trend è incerto: semaforo giallo.
""", "Cosa vogliono dire questi numeri")

    lista = notizie_di(ticker)
    ev = eventi.evento_vicino(ticker, pd.Timestamp.now().date())
    if ev:
        st.markdown(f'<div class="avviso" style="--c:#f5a524"><span class="ic">📅</span><div class="txt">'
                    f'<b>Evento in arrivo</b>: {ev}. Il bot qui non apre nuove operazioni.</div></div>', unsafe_allow_html=True)
    if lista:
        sezione("Notizie", "per informarti, non decidono le operazioni")
        st.markdown(html_notizie(lista), unsafe_allow_html=True)

    s = coach.analizza(df)
    ric_ok = bool((memoria("ricerca_esito.json") or {}).get("vincitrice"))
    sezione("Il tutor", "cosa fare oggi")
    st.markdown('<div class="chips">' + "".join(f'<span class="chip">{coach.ETICHETTE[k][s[k]][0]} {coach.ETICHETTE[k][s[k]][1]}</span>'
                                                for k in ("trend", "momento", "vol")) + "</div>", unsafe_allow_html=True)
    fare, non = coach.consigli(s, ric_ok)
    card('<div class="t">Cosa fare</div><ul class="ul si">' + "".join(f"<li>{x}</li>" for x in fare) + "</ul>")
    card('<div class="t">Cosa non fare</div><ul class="ul no">' + "".join(f"<li>{x}</li>" for x in non) + "</ul>")

    cambio = cambio_eur(valuta)
    rischio = L.rischio_per(ticker, PIANO, ss.rischio)
    metodi = [x for x in coach.metodi_stop(s, ss.capitale * cambio, rischio) if x["distanza"] > 0]
    cons = next((x for x in metodi if x["consigliato"]), metodi[0])
    sezione("Dove mettere lo stop loss")
    professore("stop_" + ticker, """
Lo **stop loss** è il prezzo a cui l'operazione si chiude da sola in perdita. Si decide **prima** di entrare.
- **Volatilità (2 ATR)**: distanza pari a due giornate normali di movimento. È la regola standard del bot.
- **Minimo recente**: un po' sotto il prezzo più basso degli ultimi 10 giorni. Se il prezzo scende lì sotto, l'idea era sbagliata.
- **Percentuale**: una distanza fissa in %. Semplice, ma non tiene conto di quanto si muove il mercato.

**La quantità viene dallo stop**: più lontano lo metti, meno quote compri, così la perdita massima resta sempre la stessa
(l'1% del conto). Il **take profit** sta al doppio della distanza: vincendo 1 volta su 3 sei già in pari.
""", "Come scelgo lo stop loss?")
    brevi = {"atr": "Volatilità", "struttura": "Minimo recente", "percentuale": "Percentuale"}
    scelta = st.segmented_control("Stop", [x["chiave"] for x in metodi], default=cons["chiave"], required=True,
                                  format_func=lambda k: brevi.get(k, k), key=f"stop_{ticker}", label_visibility="collapsed", width="stretch")
    scelto = next(x for x in metodi if x["chiave"] == scelta)
    dec = 4 if s["close"] < 10 else 2
    for x in metodi:
        st.markdown(f'<div class="stop{" on" if x is scelto else ""}"><div class="a"><span>{x["nome"]}'
                    f'{"<span class=tag>CONSIGLIATO</span>" if x["consigliato"] else ""}</span><span>{sim}{prezzo(x["stop"])}</span></div>'
                    f'<div class="b">distanza {num(x["distanza"], dec)} ({num(x["distanza_atr"], 1)} ATR) · {quote(x["quote"])} quote · '
                    f'rischio {num(x["rischio"] / cambio)} €</div><div class="txt">{x["perche"]}</div>'
                    + (f'<div class="warn">{x["problema"]}</div>' if x["problema"] else "") + "</div>", unsafe_allow_html=True)
    tp = coach.take_profit(s, scelto)
    sezione("Quanto vuoi rischiare?")
    scelte = {"0,25%": 0.25, "0,5%": 0.5, "1% (come il bot)": 1.0}
    if s["vol"] == "alta" or L.is_cripto(ticker):
        scelte = {"0,25%": 0.25, "0,5% (consigliato qui)": 0.5, "1%": 1.0}
    rq = st.pills("Rischio", list(scelte), default=[k for k in scelte if "bot" in k or "consigliato" in k][0],
                  key=f"risk_{ticker}", label_visibility="collapsed") or list(scelte)[1]
    rischio = scelte[rq]
    p = L.piano_distanza(ss.capitale * cambio, rischio, v["close"], scelto["distanza"])
    st.markdown(f'<div class="nota">Su un conto da {num(ss.capitale, 0)} €: se lo stop scatta perdi circa <b>{num(p["perdita"] / cambio, 0)} €</b>, '
                f'se arriva il take profit guadagni circa <b>{num(p["guadagno"] / cambio, 0)} €</b>. Il capitale si cambia in Altro → Opzioni.</div>',
                unsafe_allow_html=True)

    sezione("Su Capital.com, passo per passo" if v["colore"] == "VERDE" else "Esercizio: se fosse verde")
    passi = [("Cerca", f"<b>{L.nome_capital(ticker, nome)}</b> e tocca il riquadro blu <b>Compra</b>"),
             ("Quantità (Contratti)", f"<b>{quote(p['quote'])}</b> · cancella quella proposta dall'app"),
             ("Acquista quando il prezzo è pari a", f"ON → <b>{prezzo(p['ingresso'])}</b>"),
             ("Stop-loss", f"ON → <b>{num(p['distanza'], dec)}</b> punti sotto (≈ {prezzo(p['stop'])})"),
             ("Take profit", f"ON → <b>{num(p['distanza'] * L.RR, dec)}</b> punti sopra (≈ {prezzo(p['tp'])})"),
             ("Risultato possibile", f"rischi circa <b>{num(p['perdita'] / cambio)} €</b> per guadagnarne circa <b>{num(p['guadagno'] / cambio)} €</b>")]
    card("".join(f'<div class="passo"><div class="num">{i}</div><div class="txt"><b>{a}</b><br>{b}</div></div>'
                 for i, (a, b) in enumerate(passi, 1))
         + (f'<div class="nota" style="margin-top:6px">⚠️ {tp["avviso"]}</div>' if tp.get("avviso") else "")
         + ("" if v["colore"] == "VERDE" else '<div class="nota" style="margin-top:6px">Oggi il semaforo non è verde: '
            'questi numeri servono solo per imparare.</div>'))
    sezione("Aprila sul Demo con il bot")
    if not capital.credenziali_presenti():
        card('<div class="txt">Per aprire operazioni direttamente da qui, l\'app deve potersi collegare al tuo conto <b>Demo</b>. '
             'Si fa una volta sola, sul telefono:</div><div class="passo"><div class="num">1</div><div class="txt">Apri '
             '<b>share.streamlit.io</b>, accedi, tocca <b>⋮</b> accanto a <i>tutor-trading</i> → <b>Settings</b> → <b>Secrets</b>.</div></div>'
             '<div class="passo"><div class="num">2</div><div class="txt">Scrivi queste tre righe con <b>gli stessi valori</b> che hai messo '
             'nei Secrets di GitHub, poi <b>Save</b>:<br><code>CAPITAL_API_KEY = "…"</code><br><code>CAPITAL_IDENTIFIER = "…"</code><br>'
             '<code>CAPITAL_PASSWORD = "…"</code></div></div><div class="nota">Non incollarli mai in chat. L\'app usa solo il conto Demo.</div>')
    else:
        ok_regole = emo == "👍"
        capito = ok_regole or st.checkbox("Il bot dice di aspettare: ho capito e voglio aprirla lo stesso (è un esercizio)",
                                          key=f"capito_{ticker}")
        if st.button(f"Apri {nome} sul Demo", type="primary", width="stretch", icon=":material/bolt:",
                     disabled=not capito, key=f"apri_demo_{ticker}"):
            conferma_ordine(nome, ticker, scelto["distanza"], rischio, cambio)

    with st.expander("✅ Checklist prima di premere Compra"):
        voci = ["C'è scritto Demo nell'app", "Il semaforo è verde e ho letto il perché", "Ho scelto lo stop e so perché sta lì",
                "Ho scritto la quantità calcolata", "Stop-loss e Take profit sono attivi", "Ho scritto nel diario perché entro"]
        fatte = sum(st.checkbox(x, key=f"chk_{ticker}_{i}") for i, x in enumerate(voci))
        st.progress(fatte / len(voci), text=f"{fatte} su {len(voci)}")


# ==============================================================================
# CHAT CON IL BOT
# ==============================================================================
def analizza_per_chat(nome: str) -> dict | None:
    ticker = MERCATI.get(nome, (None, None))[0]
    d = dati_di(ticker) if ticker else None
    if d is None or len(d) < L.EMA_PERIODO + 50:
        return None
    df = prepara(d)
    v = L.valuta(df)
    s = coach.analizza(df)
    metodi = coach.metodi_stop(s, ss.capitale * cambio_eur(MERCATI[nome][1]), L.rischio_per(ticker, PIANO, ss.rischio))
    cons = next((m for m in metodi if m["consigliato"]), metodi[0])
    fare, _ = coach.consigli(s, True)
    return {"colore": v["colore"], "sintesi": v["sintesi"], "trend": s["trend"], "momento": s["momento"], "vol": s["vol"],
            "stop_nome": cons["nome"].lower(), "stop": prezzo(cons["stop"]), "tp": prezzo(coach.take_profit(s, cons)["tp"]),
            "consiglio": re.sub("<[^>]+>", "", fare[0]) if fare else "aspettare."}


def parere_per_chat(nome: str) -> dict | None:
    ticker = MERCATI.get(nome, (None, None))[0]
    d = dati_di(ticker) if ticker else None
    if d is None or len(d) < L.EMA_PERIODO + 50:
        return None
    df = prepara(d)
    v, s_ = L.valuta(df), coach.analizza(df)
    mem = memoria() or {}
    emo, titolo, _, pro, contro = giudizio(v, s_, eventi.evento_vicino(ticker, pd.Timestamp.now().date()),
                                           any(ticker_di(p) == ticker for p in (mem.get("posizioni") or [])))
    metodi = coach.metodi_stop(s_, ss.capitale * cambio_eur(MERCATI[nome][1]), 1.0)
    cons = next((m_ for m_ in metodi if m_["consigliato"]), metodi[0])
    return {"emoji": emo, "titolo": titolo, "pro": pro, "contro": contro, "stop": prezzo(cons["stop"]),
            "tp": prezzo(coach.take_profit(s_, cons)["tp"]), "quote": quote(cons["quote"])}


def schermata_chat():
    m, ric = memoria(), memoria("ricerca_esito.json")
    etichetta, col, frase = stato_bot(m, ric)
    occhi = occhi_bot(m, ric)
    st.markdown(f'<div class="chat-hero">{robot(96, occhi)}<div class="top h1" style="font-size:1.25rem;font-weight:800;color:var(--testo)">'
                f'Sentinella</div><div class="nota"><span class="dot" style="background:{col}"></span> {etichetta} · '
                f'risponde con i dati veri del bot</div></div>', unsafe_allow_html=True)
    if not ss.chat:
        ss.chat = [("bot", f"Ciao! 👋 Sono Sentinella, il tuo bot di trading. {frase}<br>"
                           "Chiedimi pure qualcosa, oppure tocca uno dei suggerimenti.")]
    ctx = {"memoria": m, "ricerca": ric, "piano": PIANO, "panoramica": panoramica(), "analizza": analizza_per_chat,
           "notizie": lambda nome: notizie_di(MERCATI[nome][0]) if nome in MERCATI else [], "evento": eventi.evento_vicino,
           "parere": parere_per_chat}

    def chiedi(testo: str):
        ss.chat.append(("io", testo.replace("<", "&lt;")))
        try:
            ss.chat.append(("bot", chat_bot.rispondi(testo, ctx)))
        except Exception:
            ss.chat.append(("bot", "Ops, qualcosa è andato storto nel rispondere. Riprova tra poco."))

    testo = st.chat_input("Scrivi al bot…")
    if testo:
        chiedi(testo)
    if ss.get("domanda"):
        chiedi(ss.pop("domanda"))
    nuovo = ss.get("chat_visti", 1) < len(ss.chat)
    html = ""
    for i, (chi, t) in enumerate(ss.chat[-30:]):
        ultimo = i == len(ss.chat[-30:]) - 1
        if chi == "bot":
            anim = nuovo and ultimo
            html += (f'<div class="msg bot">{robot(28, occhi)}<div class="bub{" nuovo" if anim else ""}">'
                     + ('<span class="puntini"><i></i><i></i><i></i></span>' if anim else "") + f'<span class="tx">{t}</span></div></div>')
        else:
            html += f'<div class="msg io"><div class="bub">{t}</div></div>'
    st.markdown(html, unsafe_allow_html=True)
    ss.chat_visti = len(ss.chat)
    scelta = st.pills("Suggerimenti", chat_bot.SUGGERIMENTI, key=f"sugg_{len(ss.chat)}", label_visibility="collapsed")
    if scelta:
        chiedi(scelta)
        st.rerun()
    if len(ss.chat) > 2:
        components.html("<script>const d=window.parent.document;const m=d.querySelectorAll('.msg');"
                        "if(m.length)m[m.length-1].scrollIntoView({behavior:'smooth',block:'center'});</script>", height=0)
    if len(ss.chat) > 1:
        st.button("Nuova chat", icon=":material/refresh:", on_click=lambda: ss.update(chat=[]))
    st.markdown('<div class="nota" style="text-align:center;margin-top:8px">Scopo didattico, non è consulenza finanziaria.</div>',
                unsafe_allow_html=True)


# ==============================================================================
# IMPARA
# ==============================================================================
LEZIONI = [
    ("shield", "Perché il rischio zero non esiste", """
Nessuno sa cosa farà il prezzo domani. Ogni strategia ha operazioni vincenti e perdenti: chi promette guadagni sicuri
ti sta vendendo qualcosa. La differenza la fa **perdere poco quando sbagli**.

| Se perdi | Per tornare in pari ti serve |
|---|---|
| −10% | +11% |
| −25% | +33% |
| −50% | +100% |
| −75% | +300% |
"""),
    ("show_chart", "EMA 200, RSI e ATR in parole semplici", f"""
- **EMA 200 → il trend.** Media dei prezzi degli ultimi 200 giorni circa. Sopra = trend positivo, sotto = negativo: non si compra.
- **RSI → il momento.** Da 0 a 100. Tra {L.RSI_MIN} e {L.RSI_MAX} in un trend positivo il prezzo ha fatto una pausa. Sopra {L.RSI_TIRATO} è tirato.
- **ATR → la volatilità.** Quanto si muove in media in un giorno. Serve a mettere lo stop fuori dal rumore.
"""),
    ("target", "Dove mettere lo stop loss (e dove no)", """
1. Si decide **prima** di entrare e si imposta **insieme** all'ordine.
2. Meglio **un po' sotto il minimo recente**, se è a una distanza sensata (1,5-3,5 ATR); altrimenti **2 ATR**.
3. **Mai troppo stretto** (sotto 1 ATR): lo tocca il rumore di una giornata.
4. **Mai allontanarlo** dopo: è così che una piccola perdita diventa grande.
5. Si può **avvicinare** quando il prezzo sale (al pareggio dopo +1 volta il rischio).
6. **La quantità viene dallo stop**: stop più lontano = meno quote, rischio sempre uguale.
"""),
    ("percent", "La regola dell'1%", """
Su una singola operazione non si rischia mai più dell'**1% del capitale** (0,5% sulle cripto).
Anche 10 perdite di fila lasciano circa il 90% del conto. La formula:
**quote = (capitale × 1%) ÷ (prezzo di entrata − stop loss)**.
"""),
    ("balance", "Perché vincere spesso non basta", """
Nei test, un take profit vicino vince il 78% delle volte ma **perde soldi**: tante piccole vincite, poi uno stop se le mangia tutte.
Con take profit al doppio dello stop (1:2) basta vincere circa 1 volta su 3 per non perdere.
"""),
    ("checklist", "Le regole d'oro", """
1. Prima il **Demo**, poi forse i soldi veri.
2. Mai più dell'**1%** per operazione.
3. **Stop sempre**, deciso prima, mai spostato più lontano.
4. Solo **a favore del trend**.
5. Dopo 3 perdite di fila, **pausa**.
6. Tieni un **diario**.
7. Il bot è un aiuto, **non un oracolo**.
"""),
]


LEZIONI_DUBBI = [
    ("savings", "Perché non chiudere appena sono a +600 €?", """
Esempio con **10 operazioni**, rischiando 1.000 € ciascuna:

| | Vinte | Perse | Risultato |
|---|---|---|---|
| Chiudo a **+600 €** | 6 × 600 = +3.600 € | 4 × 1.000 = −4.000 € | **−400 €** |
| Aspetto il take profit **+2.000 €** | 4 × 2.000 = +8.000 € | 6 × 1.000 = −6.000 € | **+2.000 €** |

Nel primo caso vinci più spesso **e perdi soldi**; nel secondo perdi più spesso **e guadagni**.
Conta quanto guadagni quando vinci rispetto a quanto perdi quando sbagli. Lo abbiamo verificato sul passato:
incassare metà a +1.000 € fa vincere più spesso ma, sui 20 mercati principali, fa perdere.
"""),
    ("trending_down", "Perché il bot non vende allo scoperto nei crolli?", """
Vendere allo scoperto vuol dire scommettere che il prezzo scenda. Lo abbiamo provato in **30 versioni** su 3 anni e 74 mercati:
**hanno perso tutte**. Nei crolli i prezzi rimbalzano spesso e forte, e chi ha venduto viene buttato fuori dallo stop sul rimbalzo.
In un crollo il bot **si protegge**: gli stop chiudono le posizioni, il semaforo diventa rosso e non compra più,
e si ferma da solo se il conto perde più del 2% in un giorno.
"""),
    ("receipt_long", "Cosa sono le commissioni notturne dei CFD?", """
Con un CFD non possiedi l'azione: Capital.com ti "presta" i soldi per la posizione e ogni notte ti fa pagare gli interessi,
circa il **9% l'anno** del valore. Per un'operazione di pochi giorni è poco; per una tenuta mesi è tanto.
Per questo il trend mensile con i CFD rende circa l'1% l'anno, con ETF veri circa il 10-12%. In Home trovi il confronto.
"""),
]

GUIDE = [
    ("tune", "Mettere o cambiare stop loss e take profit su Capital.com", """
1. Apri **Portafoglio** e tocca l'operazione.
2. Tocca **Modifica**.
3. **Stop-loss**: accendi l'interruttore. Accanto puoi scegliere **Normale** o **Garantito** (il garantito chiude esattamente
   al tuo prezzo anche se il mercato fa un salto, ma ha un piccolo costo se scatta).
4. Nel menu sotto scegli **Livello di prezzo** (il più chiaro) e scrivi il prezzo: per un acquisto, **sotto** il prezzo attuale.
5. **Take profit**: accendi l'interruttore, scegli **Livello di prezzo** e scrivi un prezzo **sopra** quello attuale.
6. Tocca **Aggiorna le posizioni**.

⚠️ Sulle operazioni del bot **non cambiare niente a mano**: rovini il suo conteggio. Se vedi "Multiplo" è perché su quel
mercato ci sono più operazioni (per esempio una della Palestra e una del trend mensile) e l'app le mostra insieme.
"""),
    ("shopping_cart", "Aprire un'operazione come farebbe il bot", """
1. In **Mercati** tocca il mercato: guarda il **semaforo** e il **tutor**.
2. Se è verde, scorri fino a **"Su Capital.com, passo per passo"**: lì trovi i numeri esatti.
3. Su Capital.com cerca lo strumento e tocca **Compra**.
4. **Quantità (Contratti)**: scrivi quella calcolata dall'app (non quella proposta).
5. Accendi **Stop-loss** e **Take profit** e scrivi le distanze indicate.
6. Controlla la **checklist** in fondo alla pagina del mercato e conferma.
"""),
    ("send", "Usare il bot su Telegram", """
- **/stato** — come sta il conto e cosa ha aperto il bot.
- **/resoconto** — il riassunto della settimana.
- **/stop** — il bot smette di aprire nuove operazioni (quelle aperte restano protette dai loro stop).
- **/riprendi** — riparte.

Dalle 23 alle 7 i messaggi arrivano **senza suono**. Il lunedì mattina arriva il resoconto della settimana.
"""),
    ("install_mobile", "Mettere l'app nella schermata Home del telefono", """
1. Apri in **Chrome** l'indirizzo **tutor-trading-ale.streamlit.app/?embed=true**.
2. Tocca **⋮** (in alto a destra) → **Aggiungi a schermata Home**.
3. Si apre a schermo intero come un'app vera.

⭐ **Usa sempre questo indirizzo**: **tutor-trading-ale.streamlit.app/?embed=true**
Con *?embed=true* alla fine spariscono i pulsanti di Streamlit in basso a destra ("Gestisci l'app", la corona rossa,
la foto) che coprono la barra delle sezioni. Anche i link nei messaggi Telegram del bot usano già questo indirizzo.
"""),
]


def schermata_impara():
    testata("Impara", f'<span class="pill">{len(LEZIONI) + len(LEZIONI_DUBBI) + len(GUIDE)} lezioni</span>')
    st.markdown(f'<div class="bot-card" style="margin-top:0">{robot(44)}<div class="txt">Lezioni brevi, una alla volta. '
                'Sono le stesse regole che seguo io quando opero. Se hai un dubbio, chiedimelo in <b>chat</b>.</div></div>',
                unsafe_allow_html=True)
    vista = st.segmented_control("Tipo", ["Le basi", "I tuoi dubbi", "Guide pratiche"], default="Le basi", required=True,
                                 key="impara_vista", label_visibility="collapsed", width="stretch")
    elenco = {"Le basi": LEZIONI, "I tuoi dubbi": LEZIONI_DUBBI, "Guide pratiche": GUIDE}[vista]
    for i, (icona, titolo, testo) in enumerate(elenco, 1):
        with st.expander(f":material/{icona}: {i}. {titolo}"):
            st.markdown(testo)
    sezione("Calcolatrice della posizione")
    with st.container(border=True):
        c1, c2 = st.columns(2)
        def leggi(testo: str) -> float:
            try:
                return float(testo.replace(".", "").replace(",", ".") if "," in testo else testo)
            except ValueError:
                return 0.0
        entrata = leggi(c1.text_input("Prezzo di entrata", "50,00"))
        stop = leggi(c2.text_input("Stop loss", "48,00"))
        if entrata <= 0 or stop <= 0:
            st.error("Scrivi i prezzi con i numeri, per esempio 50,25.")
            return
        if stop >= entrata:
            st.error("Per un acquisto lo stop deve stare sotto l'entrata.")
        else:
            dist = entrata - stop
            q = min(ss.capitale * ss.rischio / 100 / dist, ss.capitale / entrata)
            st.markdown(f'<div class="txt">Con {num(ss.capitale, 0)} € e rischio {pct(ss.rischio)}%: compri <b>{quote(q)}</b> quote, '
                        f'take profit a <b>{prezzo(entrata + 2 * dist)}</b>. Se va male perdi circa <b>{num(q * dist)} €</b>, '
                        f'se va bene guadagni circa <b>{num(q * dist * 2)} €</b>.</div>', unsafe_allow_html=True)


# ==============================================================================
# ALTRO: piano, ricerca, verifica sul passato, impostazioni
# ==============================================================================
def schermata_altro():
    testata("Altro")
    ric = memoria("ricerca_esito.json")
    vista = st.segmented_control("Sezione", ["Piano", "Ricerca", "Backtest", "Opzioni"], default="Piano", required=True,
                                 key="altro_vista", label_visibility="collapsed", width="stretch")
    P = PIANO
    if vista == "Piano":
        cap = float(P.get("capitale", 0))
        voci = [("Capitale", f"{num(cap, 0)} €", "Palestra sul Demo" if P.get("palestra") else "il piano"),
                ("Obiettivo", f"{num(float(P.get('obiettivo', 0) or 0), 0)} €", "sul Demo"),
                ("Rischio", f"{pct(P.get('rischio_per_operazione', 1))}%", f"cripto {pct(P.get('rischio_cripto', 0.5))}%"),
                ("Max aperte", str(P.get("max_posizioni_aperte", 3)), "operazioni insieme"),
                ("Stop giorno", f"−{P.get('stop_giornaliero_pct', 2)}%", f"−{num(cap * P.get('stop_giornaliero_pct', 2) / 100, 0)} €"),
                ("Stop mese", f"−{P.get('stop_mensile_pct', 8)}%", f"−{num(cap * P.get('stop_mensile_pct', 8) / 100, 0)} €")]
        st.markdown('<div class="griglia2">' + "".join(f'<div class="mini"><div class="k">{k}</div><div class="v">{v}</div><div class="s">{s}</div></div>'
                                                       for k, v, s in voci) + "</div>", unsafe_allow_html=True)
        sezione("Il percorso")
        for i, f in enumerate(P.get("fasi", []), 1):
            card(f'<div class="passo" style="border:none;padding:0"><div class="num">{i}</div><div>'
                 f'<div class="t">{f["nome"]} <span class="nota">· {f["durata"]}</span></div><div class="txt">{f["cosa"]}</div>'
                 f'<div class="nota" style="margin-top:4px">🎯 {f["traguardo"]}</div></div></div>')
    elif vista == "Ricerca":
        if not ric:
            card('<div class="txt">La ricerca non è ancora disponibile.</div>')
            return
        v = ric.get("vincitrice")
        card(f'<div class="t">{"✅ Regola promossa" if v else "Nessuna regola promossa"}</div>'
             f'<div class="txt">{("Strategia " + v["strategia"] + ", take profit 1:" + str(int(v["rr"]))) if v else "Con i costi reali nessuna combinazione ha un vantaggio affidabile anche sui mercati mai visti. Per questo il bot opera in Palestra: per studiare."}'
             f'</div><div class="nota" style="margin-top:6px">Ricerca del {pd.Timestamp(ric["data"]):%d/%m/%Y} · si ripete ogni domenica</div>')
        conf = ric.get("configurazioni") or []
        if conf:
            st.dataframe(pd.DataFrame([{"Strategia": c["strategia"], "TP": f"1:{c['rr']:.0f}", "Pareggio": "sì" if c["pareggio"] else "no",
                                        "Quando": c["filtro"], "PF 20 mercati": c["base"]["profit_factor"],
                                        "PF mai visti": c["mai_visti"]["profit_factor"], "OK": "✅" if c["promossa"] else ""}
                                       for c in conf]), hide_index=True, width="stretch")
            st.markdown('<div class="nota">PF = profit factor: guadagni ÷ perdite. Sopra 1,2 su entrambi i gruppi la regola viene promossa.</div>',
                        unsafe_allow_html=True)
    elif vista == "Backtest":
        card('<div class="txt">Le regole del semaforo provate sugli ultimi 3 anni dei 20 mercati, con spread e commissioni notturne.</div>')
        if st.button("Esegui la verifica", type="primary", width="stretch", icon=":material/play_arrow:"):
            ss.bt = True
        if ss.get("bt"):
            with st.spinner("Rigioco 3 anni di mercati…"):
                try:
                    r = calcola_backtest(float(P.get("capitale", 1000)))
                except Exception:
                    r = {"n": 0}
            if not r.get("n"):
                st.error("Non sono riuscito a completare la verifica. Riprova più tardi.")
                return
            st.plotly_chart(grafico_linea(r["curva"], 200, base=float(P.get("capitale", 1000))), width="stretch",
                            config={"displayModeBar": False})
            professore("backtest", """
- La **linea** è come sarebbe cambiato il capitale seguendo le regole del semaforo negli ultimi 3 anni, con spread e
  commissioni notturne. La **tratteggiata** è il capitale di partenza.
- **Risultato** = guadagno o perdita totale. **All'anno** = lo stesso, diviso per anno.
- **Vinte** = percentuale di operazioni chiuse in guadagno. Da sola non basta: conta quanto vinci rispetto a quanto perdi.
- **Discesa peggiore** = la perdita più grande dal punto più alto. È quanto devi essere pronto a sopportare senza cambiare le regole.
""", "Come si legge la verifica sul passato")
            giudizio, spiegazione = backtest.verdetto(r)
            st.markdown('<div class="griglia2">' + "".join(
                f'<div class="mini"><div class="k">{k}</div><div class="v">{val}</div></div>'
                for k, val in [("Risultato", f"{r['rendimento_pct']:+.1f}%".replace(".", ",")), ("All'anno", f"{r['annuo_pct']:+.1f}%".replace(".", ",")),
                               ("Vinte", f"{r['win_rate']:.0f}%"), ("Discesa peggiore", f"{r['max_dd_pct']:.1f}%".replace(".", ","))])
                + "</div>", unsafe_allow_html=True)
            card(f'<div class="txt"><b>{giudizio[:1].upper() + giudizio[1:]}.</b> {spiegazione}</div>')
    else:
        st.number_input("Capitale per i calcoli (€)", min_value=100.0, step=100.0, key="capitale")
        st.select_slider("Rischio per operazione", options=[0.25, 0.5, 0.75, 1.0], key="rischio",
                         format_func=lambda x: f"{pct(x)}% del capitale")
        st.markdown('<div class="nota">Servono per i numeri dell\'app (quote, stop, risultati possibili). Il bot usa il suo piano.</div>',
                    unsafe_allow_html=True)
        card('<div class="t">Comandi del bot su Telegram</div><div class="txt">/stato · /resoconto · /stop · /riprendi</div>')


# ==============================================================================
# INSTRADAMENTO + BARRA IN BASSO
# ==============================================================================
if ss.pagina not in PAGINE:
    ss.pagina = "home"
ss.barra = ss.pagina
with st.container(key="navbar"):
    st.segmented_control("Navigazione", list(PAGINE), format_func=lambda k: PAGINE[k], required=True, key="barra",
                         on_change=da_barra, label_visibility="collapsed", width="stretch")
# scorri col dito a destra / sinistra per cambiare scheda (come le app moderne)
components.html("""<script>
const d = window.parent.document;
if (!d.__ttSwipe) { d.__ttSwipe = true; let x0 = null, y0 = null, t0 = 0, ok = true;
  d.addEventListener('touchstart', e => { const t = e.touches[0]; x0 = t.clientX; y0 = t.clientY; t0 = Date.now();
    ok = !e.target.closest('.st-key-carosello, .js-plotly-plot, .st-key-navbar, input, textarea, [data-baseweb="slider"]'); }, {passive: true});
  d.addEventListener('touchend', e => { if (x0 === null || !ok) return; const t = e.changedTouches[0], dx = t.clientX - x0, dy = t.clientY - y0;
    x0 = null; if (Math.abs(dx) < 70 || Math.abs(dy) > 60 || Date.now() - t0 > 700) return;
    const b = [...d.querySelectorAll('.st-key-navbar button')]; const i = b.findIndex(x => x.getAttribute('aria-checked') === 'true');
    const j = dx < 0 ? i + 1 : i - 1; if (j >= 0 && j < b.length) b[j].click(); }, {passive: true}); }
</script>""", height=0)
{"home": schermata_home, "mercati": schermata_mercati, "chat": schermata_chat,
 "impara": schermata_impara, "altro": schermata_altro}[ss.pagina]()
