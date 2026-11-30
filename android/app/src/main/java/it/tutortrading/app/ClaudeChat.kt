package it.tutortrading.app

import android.content.Context
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Chiave dell'API di Claude, cifrata sul telefono (stesso archivio delle chiavi di Capital.com). */
object ChiaveClaude {
    fun leggi(ctx: Context): String? = runCatching { Chiavi.leggiValore(ctx, "anthropic") }.getOrNull()?.takeIf { it.isNotBlank() }
    fun salva(ctx: Context, chiave: String) = Chiavi.salvaValore(ctx, "anthropic", chiave.trim())
}

private const val ISTRUZIONI = """Sei Sentinella, il bot di trading personale dell'utente, e il suo tutor. Rispondi SEMPRE in italiano, in modo chiaro e
concreto, come un professore paziente che parla a un principiante. Usa i numeri veri qui sotto: non inventare dati che non ci sono, e se un
dato manca dillo. Il conto è un conto DEMO su Capital.com (soldi finti, per allenarsi).

Come lavora il bot:
- Palestra: compra quando il semaforo di un mercato diventa verde (prezzo sopra la media di 200 giorni di almeno 1 ATR, RSI tra 30 e 45 che
  risale). Stop loss a 2 ATR sotto l'ingresso, take profit al doppio della distanza, rischio 1% del conto (0,5% sulle cripto), al massimo 10
  operazioni aperte, chiusura dopo 60 giorni di borsa. Non compra prima delle decisioni della Fed o dei conti trimestrali.
- Trend mensile: il primo giorno di ogni mese tiene i mercati che salgono da 6 mesi (50.000 € dedicati), con stop e take profit larghi.
- Non vende mai allo scoperto: la ricerca ha mostrato che tutte le versioni al ribasso perdevano.
- Ogni domenica rifà una ricerca su 3 anni e 74 mercati con i costi veri; finora nessuna regola ha un vantaggio affidabile, per questo è "palestra".
- I CFD costano commissioni notturne (circa 9% l'anno): il trend mensile con ETF/azioni vere renderebbe molto di più.

Regole per te: non promettere guadagni, non dare certezze sul futuro, ricorda il rischio quando serve. Puoi spiegare, confrontare, fare
esempi con i numeri dell'utente, dire cosa faresti secondo le regole del bot. Non puoi aprire o chiudere operazioni dalla chat: se l'utente
vuole aprirne una, digli di andare in Mercati → il mercato → "Apri sul Demo". Usa **grassetto** per le cifre importanti e frasi brevi; niente
tabelle."""

/** Fotografia dei dati veri da dare a Claude come contesto. */
fun contesto(s: Stato): String {
    val sb = StringBuilder()
    val m = s.memoria
    if (m != null) {
        sb.append("CONTO: saldo ${num(m.saldo)} €, risultato del bot ${euro(m.risultatoBot)} (da ${num(m.partenza)} €), oggi ${euro(m.oggi)}, " +
                  "obiettivo ${num(m.obiettivoVero, 0)} €. Stato: ${statoBot(m, s.ricerca).etichetta}. Ultimo controllo: ${m.ultimoGiro}.\n")
        if (m.tensione) sb.append("Mercati in tensione: VIX ${m.vix}.\n")
        sb.append("Commissioni notturne pagate: ${num(-m.costiNotte)} €.\n")
        sb.append("OPERAZIONI APERTE (${m.tutte.size}):\n")
        m.tutte.forEach { p -> sb.append("- [${p.tipo}] ${p.nome}: ${quote(p.size)} a ${prezzo(p.livello)}, ora ${p.bid?.let { prezzo(it) } ?: "?"}, " +
                                         "stop ${p.stop?.let { prezzo(it) } ?: "nessuno"}, take profit ${p.tp?.let { prezzo(it) } ?: "nessuno"}, risultato ${euro(p.upl)}\n") }
        sb.append("ULTIME DECISIONI DEL BOT:\n")
        m.decisioni.take(25).forEach { d -> sb.append("- ${d.ora?.let { "${it.dayOfMonth}/${it.monthValue} ${it.hour}:${"%02d".format(it.minute)}" }} ${d.mercato}: ${d.decisione} (${d.motivo})\n") }
    }
    s.ricerca?.let { sb.append("RICERCA del ${it.data}: ${it.promossa ?: "nessuna regola promossa"}.\n") }
    sb.append("MERCATI OGGI (nome: semaforo, prezzo, variazione oggi, RSI, distanza dalla EMA 200):\n")
    MERCATI.forEach { mm ->
        val se = s.serie[mm.ticker] ?: return@forEach
        if (se.n < EMA_PERIODO + 2) return@forEach
        val i = se.n - 1
        sb.append("- ${mm.nome}: ${se.colore().name.lowercase()}, ${prezzo(se.ultimo)} ${mm.valuta}, ${pct(se.variazione)}, RSI ${se.rsi[i].toInt()}, " +
                  "${pct((se.ultimo / se.ema[i] - 1) * 100, 1)}\n")
    }
    return sb.toString()
}

suspend fun chiediClaude(chiave: String, domanda: String, storia: List<Pair<Boolean, String>>, dati: String): String = withContext(Dispatchers.IO) {
    val client = AnthropicOkHttpClient.builder().apiKey(chiave).build()
    try {
        val b = MessageCreateParams.builder()
            .model("claude-opus-5-5")
            .maxTokens(4000L)
            .system(ISTRUZIONI + "\n\nDATI VERI DI ADESSO:\n" + dati)
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.MEDIUM).build())
            .addBeta("server-side-fallback-2026-07-01")
            .fallbacksDefault()
        // conversazione: deve iniziare con l'utente e alternare utente / bot
        var ultimoBot: Boolean? = null
        val turni = mutableListOf<Pair<Boolean, String>>()
        for ((bot, t) in storia.takeLast(12)) {
            if (turni.isEmpty() && bot) continue
            if (bot == ultimoBot) turni[turni.size - 1] = bot to (turni.last().second + "\n" + t) else turni.add(bot to t)
            ultimoBot = bot
        }
        if (turni.isNotEmpty() && !turni.last().first) turni.removeAt(turni.size - 1)
        turni.forEach { (bot, t) -> if (bot) b.addAssistantMessage(t) else b.addUserMessage(t) }
        b.addUserMessage(domanda)
        val r = client.beta().messages().create(b.build())
        if (r.stopReason().orElse(null) == BetaStopReason.REFUSAL) return@withContext "Su questa domanda non posso aiutarti. Prova a riformularla."
        r.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("\n").trim().ifEmpty { "Non ho una risposta, riprova." }
    } finally {
        client.close()
    }
}
