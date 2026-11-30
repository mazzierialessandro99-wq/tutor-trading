package it.tutortrading.app

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * IA LOCALE: un piccolo modello linguistico open source che gira DENTRO il telefono (Google MediaPipe).
 * Niente abbonamenti né chiavi: si scarica una volta (circa 0,5-1,5 GB) e poi funziona anche senza internet.
 * Prima di rispondere fa ricerche online gratuite (notizie di Yahoo Finanza, Wikipedia, DuckDuckGo) e le usa come fonte.
 */
object IALocale {
    // repository di modelli già convertiti per i telefoni, in ordine di preferenza (il primo disponibile vince)
    private val REPO = listOf("litert-community/Qwen2.5-1.5B-Instruct", "litert-community/Gemma3-1B-IT", "litert-community/Qwen2.5-0.5B-Instruct")

    private var motore: LlmInference? = null
    private var maxToken = 1280

    fun file(ctx: Context) = File(ctx.filesDir, "modello.task")
    fun pronta(ctx: Context) = file(ctx).let { it.exists() && it.length() > 50_000_000 }
    fun nome(ctx: Context) = ctx.getSharedPreferences("ia", Context.MODE_PRIVATE).getString("nome", null)

    /** Cerca il file del modello migliore disponibile (preferisce quelli con più memoria di contesto) e lo scarica. */
    suspend fun scarica(ctx: Context, avanzamento: (Float, String) -> Unit) = withContext(Dispatchers.IO) {
        var scelto: Pair<String, String>? = null
        for (repo in REPO) {
            try {
                val j = JSONObject(scarica("https://huggingface.co/api/models/$repo"))
                if (j.optString("gated", "false") !in listOf("false", "")) continue
                val a = j.optJSONArray("siblings") ?: continue
                val files = (0 until a.length()).map { a.getJSONObject(it).optString("rfilename") }.filter { it.endsWith(".task") }
                fun punti(f: String) = (Regex("ekv(\\d+)").find(f)?.groupValues?.get(1)?.toIntOrNull() ?: 1024) +
                    (if ("q8" in f) 500 else 0) - (if ("web" in f.lowercase() || "gpu" in f.lowercase()) 100000 else 0)
                val f = files.maxByOrNull { punti(it) } ?: continue
                scelto = repo to f; break
            } catch (e: Exception) { continue }
        }
        val (repo, f) = scelto ?: throw RuntimeException("Non trovo un modello scaricabile in questo momento.")
        val dest = file(ctx); val tmp = File(ctx.filesDir, "modello.part")
        val c = URL("https://huggingface.co/$repo/resolve/main/$f").openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true; c.connectTimeout = 20000; c.readTimeout = 60000
        val tot = c.contentLengthLong.takeIf { it > 0 } ?: 1_500_000_000L
        c.inputStream.use { inp -> tmp.outputStream().use { out ->
            val buf = ByteArray(1 shl 16); var letti = 0L; var n: Int; var ultimo = 0L
            while (inp.read(buf).also { n = it } > 0) {
                out.write(buf, 0, n); letti += n
                if (letti - ultimo > 5_000_000) { ultimo = letti; avanzamento((letti.toFloat() / tot).coerceAtMost(1f), "${letti / 1_000_000} di ${tot / 1_000_000} MB") }
            }
        } }
        c.disconnect()
        if (dest.exists()) dest.delete()
        tmp.renameTo(dest)
        val nome = repo.substringAfter("/")
        ctx.getSharedPreferences("ia", Context.MODE_PRIVATE).edit().putString("nome", nome).putString("file", f).apply()
        motore?.close(); motore = null
    }

    fun cancella(ctx: Context) { motore?.close(); motore = null; file(ctx).delete() }

    private fun avvia(ctx: Context): LlmInference {
        motore?.let { return it }
        val f = ctx.getSharedPreferences("ia", Context.MODE_PRIVATE).getString("file", "") ?: ""
        maxToken = Regex("ekv(\\d+)").find(f)?.groupValues?.get(1)?.toIntOrNull() ?: 1280
        val opz = LlmInference.LlmInferenceOptions.builder().setModelPath(file(ctx).absolutePath).setMaxTokens(maxToken).build()
        return LlmInference.createFromOptions(ctx, opz).also { motore = it }
    }

    /** Ricerche online gratuite: notizie del mercato citato, Wikipedia e DuckDuckGo. Testo breve, pronto per il modello. */
    suspend fun cerca(domanda: String, mercato: Mercato?): String {
        val out = StringBuilder()
        if (mercato != null) notizie(mercato.ticker).take(4).forEach { out.append("- Notizia (${it.fonte}): ${it.titolo}\n") }
        try {
            val q = URLEncoder.encode(domanda.take(120), "UTF-8")
            val w = JSONObject(scarica("https://it.wikipedia.org/w/api.php?action=query&list=search&srsearch=$q&srlimit=2&format=json&utf8=1"))
            val r = w.getJSONObject("query").getJSONArray("search")
            for (i in 0 until r.length()) {
                val s = r.getJSONObject(i)
                out.append("- Wikipedia «${s.optString("title")}»: ${s.optString("snippet").replace(Regex("<[^>]+>"), "").take(220)}\n")
            }
        } catch (e: Exception) { }
        try {
            val d = JSONObject(scarica("https://api.duckduckgo.com/?q=${URLEncoder.encode(domanda.take(120), "UTF-8")}&format=json&no_html=1&skip_disambig=1"))
            d.optString("AbstractText").takeIf { it.isNotBlank() }?.let { out.append("- DuckDuckGo: ${it.take(300)}\n") }
        } catch (e: Exception) { }
        return out.toString()
    }

    /** Pochi dati, quelli che servono alla domanda: il modello del telefono ha una memoria corta. */
    fun dati(s: Stato, mercato: Mercato?): String {
        val sb = StringBuilder()
        s.memoria?.let { m ->
            sb.append("Conto Demo: saldo ${num(m.saldo, 0)} €, risultato del bot ${euro(m.risultatoBot, 0)}, oggi ${euro(m.oggi, 0)}, ${m.tutte.size} operazioni aperte ")
            sb.append("(in corso ${euro(m.tutte.sumOf { it.upl }, 0)}).\n")
            m.tutte.sortedByDescending { kotlin.math.abs(it.upl) }.take(6).forEach { p ->
                sb.append("- ${p.nome} [${p.tipo}]: ${euro(p.upl, 0)}, ingresso ${prezzo(p.livello)}, stop ${p.stop?.let { prezzo(it) } ?: "-"}, take profit ${p.tp?.let { prezzo(it) } ?: "-"}\n")
            }
            m.decisioni.take(4).forEach { d -> sb.append("- Decisione: ${d.mercato} ${d.decisione} (${d.motivo})\n") }
        }
        val verdi = MERCATI.filter { s.serie[it.ticker]?.colore() == Colore.VERDE }.joinToString(", ") { it.nome }
        sb.append("Semafori verdi oggi: ${verdi.ifEmpty { "nessuno" }}.\n")
        if (mercato != null) s.serie[mercato.ticker]?.let { se ->
            val i = se.n - 1
            val p = parere(se, mercato.ticker, s.memoria?.palestra?.any { mercatoDi(it) == mercato } == true)
            sb.append("${mercato.nome}: prezzo ${prezzo(se.ultimo)}, oggi ${pct(se.variazione)}, semaforo ${se.colore().name.lowercase()}, RSI ${se.rsi[i].toInt()}, " +
                      "distanza dalla media 200 giorni ${pct((se.ultimo / se.ema[i] - 1) * 100, 1)}, parere del bot: ${p.titolo}.\n")
        }
        return sb.toString()
    }

    suspend fun rispondi(ctx: Context, domanda: String, s: Stato): String = withContext(Dispatchers.Default) {
        val mercato = trovaMercato(domanda)
        val motore = avvia(ctx)
        // il modello del telefono ha una memoria corta: si tiene spazio per la risposta (~350 token, ~3 caratteri a token)
        val spazio = ((maxToken - 350) * 3).coerceAtLeast(1500)
        val web = cerca(domanda, mercato).take(spazio / 3)
        val datiBot = dati(s, mercato).take(spazio / 2)
        val prompt = """Sei Sentinella, il tutor di trading dell'utente. Rispondi in italiano, in modo semplice e breve (massimo 8 frasi), come un professore
paziente. Usa SOLO i dati e le fonti qui sotto; se un'informazione non c'è, dillo. Non promettere guadagni. Il conto è un Demo (soldi finti).
Regole del bot: compra solo con trend positivo e una pausa (RSI 30-45), stop loss a 2 ATR, take profit al doppio, rischio 1% del conto, mai vendite allo scoperto.

DATI DEL BOT:
$datiBot
FONTI ONLINE:
${web.ifEmpty { "(nessuna)\n" }}
DOMANDA: $domanda
RISPOSTA:"""
        motore.generateResponse(prompt).trim()
    }
}
