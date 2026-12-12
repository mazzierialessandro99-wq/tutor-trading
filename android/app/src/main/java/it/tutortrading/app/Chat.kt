package it.tutortrading.app

import java.text.Normalizer

val SUGGERIMENTI = listOf("Come va?", "Operazioni aperte", "Cosa c'è di verde oggi?", "Perché non operi?", "Come metto lo stop loss?",
                          "Come vanno le cripto?", "Posso comprare oro?")

private val ALIAS = mapOf(
    "s&p" to "^GSPC", "sp500" to "^GSPC", "us500" to "^GSPC", "nasdaq" to "^NDX", "us100" to "^NDX", "dow" to "^DJI", "dax" to "^GDAXI",
    "ftse" to "FTSEMIB.MI", "mib" to "FTSEMIB.MI", "oro" to "GC=F", "gold" to "GC=F", "argento" to "SI=F", "petrolio" to "CL=F",
    "bitcoin" to "BTC-USD", "btc" to "BTC-USD", "ethereum" to "ETH-USD", "eth" to "ETH-USD", "solana" to "SOL-USD", "xrp" to "XRP-USD",
    "google" to "GOOGL", "facebook" to "META", "euro dollaro" to "EURUSD=X", "sterlina" to "GBPUSD=X",
)

private fun norm(t: String) = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")

fun trovaMercato(testo: String): Mercato? {
    val t = norm(testo)
    for ((k, tk) in ALIAS.entries.sortedByDescending { it.key.length }) {
        if (Regex("(?<![a-z])${Regex.escape(k)}(?![a-z])").containsMatchIn(t)) return MERCATI.firstOrNull { it.ticker == tk }
    }
    return MERCATI.firstOrNull { m ->
        val b = norm(m.nome.substringBefore(" ("))
        b.length > 2 && Regex("(?<![a-z])${Regex.escape(b)}(?![a-z])").containsMatchIn(t)
    }
}

/** Serve cercare online? Solo per notizie, fatti del mondo e definizioni: le domande sul conto e sul bot si risolvono con i suoi dati. */
fun serveOnline(testo: String): Boolean {
    val t = norm(testo)
    val sulBot = listOf("operazion", "posizion", "aperte", "chiuse", "conto", "saldo", "demo", "bot", "sentinella", "guadagn", "perso", "perdit",
                        "stop", "take profit", "mie ", "miei", "tue ", "tuoi", "palestra", "trend mensile", "ricerca")
    val mondo = listOf("notizi", "news", "guerra", "elezion", "fed", "bce", "tassi", "inflazion", "recession", "dazi", "trimestral", "utili",
                       "chi e", "cos'e", "cosa e", "cosa significa", "cosa vuol dire", "storia", "perche sale", "perche scende", "perche e sceso",
                       "perche e salito", "crollo", "economia", "previsio", "analist")
    return mondo.any { t.contains(it) } || (trovaMercato(testo) != null && sulBot.none { t.contains(it) })
}

/** Domanda che chiede un ragionamento (e non un dato): la passa all'IA del telefono. */
fun chiedeRagionamento(testo: String): Boolean {
    val t = norm(testo)
    return listOf("perche", "come mai", "spiega", "secondo te", "cosa ne pensi", "conviene", "differenza", "cosa succede", "cosa faresti",
                  "consigli", "dovrei", "meglio", "notizi", "cosa significa", "cosa vuol dire").any { t.contains(it) }
}

/** Risposte del bot: regole semplici e trasparenti sui dati veri (memoria, ricerca, prezzi). Testo con **grassetti**. */
fun rispondi(testo: String, s: Stato): String {
    val t = norm(testo)
    fun ha(vararg p: String) = p.any { t.contains(it) }
    val m = s.memoria
    val mer = trovaMercato(testo)

    if (mer != null) {
        val se = s.serie[mer.ticker] ?: return "Sto ancora caricando i prezzi di **${mer.nome}**: riprova tra qualche secondo."
        val bot = m?.palestra?.any { mercatoDi(it) == mer } == true
        val p = parere(se, mer.ticker, bot)
        val st = metodiStop(se).let { l -> l.firstOrNull { it.consigliato } ?: l.first() }
        val righe = mutableListOf("**${mer.nome}** · ${p.emoji} **${p.titolo}**")
        p.pro.forEach { righe.add("✓ $it") }; p.contro.forEach { righe.add("✕ $it") }
        if (ha("compr", "apri", "entr", "convien", "posso", "buona", "investi")) {
            righe.add("Se entri: stop loss a **${prezzo(se.ultimo - st.distanza)}**, take profit a **${prezzo(se.ultimo + RR * st.distanza)}**. " +
                      "I passi esatti sono in **Mercati → ${mer.nome}**.")
        } else righe.add(sintesi(se))
        return righe.joinToString("\n")
    }
    if (ha("ciao", "buongiorno", "buonasera", "salve", "hey")) return "Ciao! 👋 Chiedimi **come va**, le **operazioni aperte**, **cosa c'è di verde**, oppure **posso comprare l'oro?**."
    if (ha("cripto", "crypto")) {
        val c = MERCATI.filter { it.categoria == "Cripto" }.mapNotNull { mm -> s.serie[mm.ticker]?.let { mm to it } }
        if (c.isEmpty()) return "Sto ancora caricando i prezzi delle cripto."
        return "Tengo d'occhio **${c.size}** cripto:\n" + c.joinToString("\n") { (mm, se) ->
            "${mapOf(Colore.VERDE to "🟢", Colore.GIALLO to "🟡", Colore.ROSSO to "🔴")[se.colore()]} **${mm.nome}** ${pct(se.variazione)} oggi"
        } + "\nSulle cripto rischio la metà (0,5%): si muovono il doppio."
    }
    if (ha("come va", "come stai", "stato", "situazione")) {
        if (m == null) return "Non trovo ancora la mia memoria."
        val sb = statoBot(m, s.ricerca)
        return "${sb.frase}\nSaldo del conto Demo: **${num(m.saldo)} €** (${euro(m.risultatoBot)} dal bot, ${euro(m.oggi)} oggi).\n" +
               "Operazioni aperte: **${m.tutte.size}**."
    }
    if (ha("chius", "conclus", "incassat", "finit", "venduto", "vendute", "uscit")) {
        if (m == null) return "Non trovo ancora la mia memoria."
        val pal = m.chiuse.filter { it.palestra }
        val altre = m.chiuse.size - pal.size
        val conRis = pal.filter { it.euro != null }
        val righe = mutableListOf<String>()
        if (pal.isEmpty()) righe.add("Finora **nessuna operazione della palestra si è chiusa**, ed è normale.")
        else righe.add("Operazioni della palestra chiuse: **${pal.size}**" + if (conRis.isNotEmpty())
            ", risultato **${euro(conRis.sumOf { it.euro ?: 0.0 })}** (vinte ${conRis.count { (it.euro ?: 0.0) > 0 }}, perse ${conRis.count { (it.euro ?: 0.0) <= 0 }})." else ".")
        righe.add("Un'operazione si chiude **solo** in tre casi: tocca il **take profit** (incasso), tocca lo **stop loss** (perdita piccola e già messa in conto) " +
                  "oppure passano **circa 3 mesi** senza che succeda nessuna delle due. Non chiudo prima \"a sensazione\": nei test, uscire presto faceva guadagnare meno.")
        righe.add("Il take profit è lontano il doppio dello stop, quindi di solito servono **settimane**: le operazioni aperte adesso hanno pochi giorni.")
        if (altre > 0) righe.add("Le altre $altre chiusure registrate erano del **trend mensile** (prove e ribilanciamenti), non della palestra.")
        val vicine = m.palestra.filter { p -> p.tp != null && p.stop != null && p.bid != null }.map { p ->
            p to ((p.bid!! - p.stop!!) / (p.tp!! - p.stop!!)).coerceIn(0.0, 1.0) }.sortedByDescending { it.second }.take(2)
        if (vicine.isNotEmpty()) righe.add("Le più vicine al take profit: " + vicine.joinToString(", ") { (p, q) -> "**${p.nome}** (${(q * 100).toInt()}% del percorso)" } + ".")
        return righe.joinToString("\n")
    }
    if (ha("operazion", "posizion", "aperte", "aperto")) {
        if (m == null || m.tutte.isEmpty()) return "In questo momento sul conto Demo **non ci sono operazioni aperte**."
        val gruppi = m.tutte.groupBy { it.tipo }
        val nomi = mapOf("TUA" to "Tue", "BOT" to "Del bot (palestra)", "TREND" to "Del trend mensile")
        return "Sul conto Demo ci sono **${m.tutte.size}** operazioni aperte, in corso **${euro(m.tutte.sumOf { it.upl })}**.\n" +
            gruppi.entries.joinToString("\n") { (tipo, l) ->
                "**${nomi[tipo] ?: tipo}** (${euro(l.sumOf { it.upl })}):\n" + l.sortedByDescending { it.upl }.joinToString("\n") { p ->
                    "${if (p.upl >= 0) "🟢" else "🔴"} ${p.nome} ${euro(p.upl)}" + (if (p.stop == null) " · ⚠️ senza stop" else "")
                }
            } + "\nI dettagli (stop, take profit) li trovi in **Home**."
    }
    if (ha("verde", "segnal", "occasion", "cosa compro")) {
        val v = MERCATI.filter { s.serie[it.ticker]?.colore() == Colore.VERDE }
        return if (v.isNotEmpty()) "Oggi sono verdi: **${v.joinToString(", ") { it.nome }}**. Prima di entrare guarda il parere del bot nella loro pagina."
               else "Oggi nessun semaforo è verde. Si aspetta: un giorno senza operazioni non è un giorno perso."
    }
    if (ha("ricerca", "perche non", "non operi", "strategia", "palestra")) {
        val r = s.ricerca
        return if (r?.promossa != null) "La ricerca ha promosso **${r.promossa}**: la uso."
               else "Ogni domenica provo decine di regole su 3 anni e 74 mercati, con i costi veri. Questa settimana **nessuna** ha guadagnato " +
                    "anche sui mercati mai visti. In **palestra sul Demo** opero comunque la migliore trovata (rottura dei massimi a 55 giorni, take profit 1:3, solo con il mercato USA in trend), per raccogliere dati veri."
    }
    val spieg = listOf(
        listOf("stop") to "Lo **stop loss** è il prezzo a cui l'operazione si chiude da sola in perdita. Si decide **prima** di entrare: un po' sotto il minimo recente (se è a 1,5-3,5 ATR) oppure a 2 ATR. Mai troppo stretto e **mai allontanarlo** dopo.",
        listOf("take profit") to "Il **take profit** è il prezzo a cui si incassa. Lo metto al **doppio** della distanza dello stop: così basta vincere circa 1 volta su 3 per non perdere.",
        listOf("rsi") to "L'**RSI** misura quanto un prezzo è salito o sceso di recente, da 0 a 100. Sopra 70 è tirato, tra 30 e 45 in un trend positivo è una pausa: lì cerco gli ingressi.",
        listOf("ema", "media") to "La **EMA 200** è la media dei prezzi degli ultimi 200 giorni circa. Prezzo sopra = trend positivo. Compro solo sopra.",
        listOf("atr", "volatil") to "L'**ATR** è quanto si muove in media un mercato in una giornata. Lo stop sta a 2 ATR, fuori dal rumore normale.",
        listOf("leva") to "La **leva** non aumenta il guadagno medio: ti fa arrivare prima allo stop. Calcolo sempre la quantità dal rischio.",
        listOf("rischio", "1%") to "Rischio al massimo l'**1% del conto** per operazione (0,5% sulle cripto). Anche 10 perdite di fila lasciano il 90% del conto.",
        listOf("cfd", "notturn", "swap") to "Con i **CFD** si compra \"a prestito\" e ogni notte si pagano gli interessi, circa il **9% l'anno**. Con ETF o azioni vere no.",
    )
    spieg.firstOrNull { (k, _) -> k.any { t.contains(it) } }?.let { return it.second }
    return "Non sono sicuro di aver capito 🤔. Prova con: *come va?*, *operazioni aperte*, *cosa c'è di verde?*, *posso comprare Apple?*, *cos'è lo stop loss?*"
}
