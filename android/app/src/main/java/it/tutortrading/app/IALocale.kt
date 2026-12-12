package it.tutortrading.app

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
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

    // ---- download: in parallelo, a pezzi, riprende da dove si era fermato, continua anche se cambi scheda ----
    class Download(val attivo: Boolean = false, val progresso: Float = 0f, val dettaglio: String = "", val esito: String = "")
    var download by mutableStateOf(Download())
        private set
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val PEZZO = 8L shl 20          // 8 MB
    private const val CONNESSIONI = 6

    fun avviaDownload(ctx: Context, leggera: Boolean) {
        if (download.attivo) return
        val app = ctx.applicationContext
        download = Download(true, 0f, "Cerco il modello…")
        ambito.launch {
            val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
            val blocco = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tutortrading:ia").apply { acquire(3 * 60 * 60 * 1000L) }
            download = try {
                scaricaModello(app, leggera) { p, d -> download = Download(true, p, d) }
                Download(esito = "✅ IA installata. Prova a farle una domanda nella scheda Bot.")
            } catch (e: Exception) {
                Download(esito = "❌ Download interrotto: ${e.message?.take(120)}. Premi di nuovo: riparte da dove si era fermato.")
            } finally { if (blocco.isHeld) blocco.release() }
        }
    }

    private fun scegli(leggera: Boolean): Pair<String, String> {
        val elenco = if (leggera) REPO.reversed() else REPO
        for (repo in elenco) {
            try {
                val j = JSONObject(scaricaTesto("https://huggingface.co/api/models/$repo"))
                if (j.optString("gated", "false") !in listOf("false", "")) continue
                val a = j.optJSONArray("siblings") ?: continue
                val files = (0 until a.length()).map { a.getJSONObject(it).optString("rfilename") }
                    .filter { it.endsWith(".task") && "web" !in it.lowercase() && "gpu" !in it.lowercase() }
                fun punti(f: String) = (Regex("ekv(\\d+)").find(f)?.groupValues?.get(1)?.toIntOrNull() ?: 1024) +
                    (if ("q8" in f) 500 else 0) * (if (leggera) -1 else 1)
                val f = files.maxByOrNull { punti(it) } ?: continue
                return repo to f
            } catch (e: Exception) { continue }
        }
        throw RuntimeException("non trovo un modello scaricabile in questo momento")
    }

    private fun scaricaTesto(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20000; c.readTimeout = 30000
        return try { c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
    }

    private fun apri(url: String, da: Long, a: Long): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true; c.connectTimeout = 20000; c.readTimeout = 60000
        c.setRequestProperty("Range", "bytes=$da-$a")
        return c
    }

    private suspend fun scaricaModello(ctx: Context, leggera: Boolean, avanzamento: (Float, String) -> Unit) = withContext(Dispatchers.IO) {
        val pref = ctx.getSharedPreferences("ia", Context.MODE_PRIVATE)
        // se c'è un download a metà dello stesso tipo, si riprende quello
        val (repo, f) = pref.getString("parziale", null)?.split("|")?.takeIf { it.size == 3 && it[2] == leggera.toString() }?.let { it[0] to it[1] } ?: scegli(leggera)
        pref.edit().putString("parziale", "$repo|$f|$leggera").apply()
        val url = "https://huggingface.co/$repo/resolve/main/$f"
        val dest = file(ctx); val tmp = File(ctx.filesDir, "modello.part"); val fatti = File(ctx.filesDir, "modello.pezzi")
        // dimensione totale e supporto ai pezzi
        val prova = apri(url, 0, 0)
        val cr = prova.getHeaderField("Content-Range")
        val totale = cr?.substringAfter("/")?.toLongOrNull() ?: prova.contentLengthLong
        val aPezzi = prova.responseCode == 206 && totale > 0
        prova.disconnect()
        if (totale <= 0) throw RuntimeException("dimensione del file sconosciuta")
        val mb = totale / 1_000_000
        val inizio = System.currentTimeMillis()
        if (!aPezzi) {
            // il server non permette i pezzi: un solo flusso
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = true; c.connectTimeout = 20000; c.readTimeout = 60000
            c.inputStream.use { inp -> tmp.outputStream().use { out ->
                val buf = ByteArray(1 shl 17); var letti = 0L; var n: Int; var ultimo = 0L
                while (inp.read(buf).also { n = it } > 0) {
                    out.write(buf, 0, n); letti += n
                    if (letti - ultimo > 4_000_000) { ultimo = letti; avanzamento(letti.toFloat() / totale, testo(letti, totale, inizio, 0)) }
                }
            } }
        } else {
            val nPezzi = ((totale + PEZZO - 1) / PEZZO).toInt()
            val gia = if (tmp.exists() && tmp.length() == totale && fatti.exists())
                fatti.readLines().mapNotNull { it.toIntOrNull() }.toMutableSet() else mutableSetOf<Int>().also { fatti.delete() }
            RandomAccessFile(tmp, "rw").use { it.setLength(totale) }
            val daFare = (0 until nPezzi).filter { it !in gia }
            val prossimo = AtomicInteger(0)
            val letti = AtomicLong(gia.size.toLong() * PEZZO)
            val base = letti.get()
            val registro = Any()
            coroutineScope {
                val aggiorna = launch {
                    while (isActive) { delay(700); avanzamento((letti.get().toFloat() / totale).coerceAtMost(1f), testo(letti.get(), totale, inizio, base)) }
                }
                (1..CONNESSIONI).map {
                    async {
                        RandomAccessFile(tmp, "rw").use { raf ->
                            val buf = ByteArray(1 shl 17)
                            while (true) {
                                val k = prossimo.getAndIncrement()
                                if (k >= daFare.size) break
                                val pz = daFare[k]
                                val da = pz * PEZZO; val a = minOf(totale, da + PEZZO) - 1
                                var tentativo = 0
                                while (true) {
                                    var scritti = 0L
                                    try {
                                        val c = apri(url, da, a)
                                        if (c.responseCode != 206) throw RuntimeException("risposta ${c.responseCode}")
                                        c.inputStream.use { inp ->
                                            var n: Int
                                            while (inp.read(buf).also { n = it } > 0) {
                                                synchronized(raf) { raf.seek(da + scritti); raf.write(buf, 0, n) }
                                                scritti += n; letti.addAndGet(n.toLong())
                                            }
                                        }
                                        c.disconnect()
                                        if (scritti != a - da + 1) throw RuntimeException("pezzo incompleto")
                                        synchronized(registro) { fatti.appendText("$pz\n") }
                                        break
                                    } catch (e: Exception) {
                                        letti.addAndGet(-scritti)
                                        if (++tentativo >= 6) throw e
                                        delay(1500L * tentativo)
                                    }
                                }
                            }
                        }
                    }
                }.awaitAll()
                aggiorna.cancel()
            }
        }
        if (dest.exists()) dest.delete()
        tmp.renameTo(dest); fatti.delete()
        pref.edit().putString("nome", repo.substringAfter("/")).putString("file", f).remove("parziale").apply()
        motore?.close(); motore = null
    }

    private fun testo(letti: Long, totale: Long, inizio: Long, base: Long): String {
        val sec = (System.currentTimeMillis() - inizio) / 1000.0
        val vel = if (sec > 1) (letti - base) / sec else 0.0
        val resto = if (vel > 0) ((totale - letti) / vel).toLong() else -1
        val tempo = when { resto < 0 -> ""; resto < 90 -> " · meno di 2 min"; resto < 3600 -> " · circa ${resto / 60} min"; else -> " · circa ${resto / 3600} h ${resto % 3600 / 60} min" }
        return "${letti / 1_000_000} di ${totale / 1_000_000} MB · ${"%.1f".format(vel / 1_000_000)} MB/s$tempo"
    }

    fun cancella(ctx: Context) { motore?.close(); motore = null; file(ctx).delete(); download = Download() }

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
            m.tutte.sortedByDescending { kotlin.math.abs(it.upl) }.take(12).forEach { p ->
                sb.append("- ${p.nome} [${mapOf("TUA" to "aperta dall'utente", "BOT" to "del bot", "TREND" to "trend mensile")[p.tipo] ?: p.tipo}]: ${euro(p.upl, 0)}, ingresso ${prezzo(p.livello)}, stop ${p.stop?.let { prezzo(it) } ?: "-"}, take profit ${p.tp?.let { prezzo(it) } ?: "-"}\n")
            }
            val pal = m.chiuse.filter { it.palestra }
            sb.append("Operazioni della palestra chiuse finora: ${pal.size}" + (pal.filter { it.euro != null }.takeIf { it.isNotEmpty() }?.let { l -> ", risultato ${euro(l.sumOf { it.euro ?: 0.0 }, 0)}" } ?: "") +
                      ". Si chiudono solo a stop loss, take profit o dopo circa 3 mesi.\n")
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

    suspend fun rispondi(ctx: Context, domanda: String, s: Stato, giaPronto: String? = null): String = withContext(Dispatchers.Default) {
        val mercato = trovaMercato(domanda)
        val motore = avvia(ctx)
        // il modello del telefono ha una memoria corta: si tiene spazio per la risposta (~350 token, ~3 caratteri a token)
        val spazio = ((maxToken - 350) * 3).coerceAtLeast(1500)
        val web = if (serveOnline(domanda)) cerca(domanda, mercato).take(spazio / 3) else ""
        val datiBot = dati(s, mercato).take(spazio / 2)
        val sistema = """Sei Sentinella, il tutor di trading dell'utente dentro la sua app. Rispondi SEMPRE in italiano, in modo semplice e breve
(massimo 6 frasi), come un professore paziente. Usa SOLO i dati e le fonti qui sotto: se un'informazione non c'è, dillo chiaramente.
Non inventare nulla, non parlare d'altro, non promettere guadagni. Il conto è un Demo di Capital.com (soldi finti, per imparare).
Come lavora il bot: compra solo con trend positivo (prezzo sopra la media di 200 giorni) e dopo una pausa (RSI tra 30 e 45 che risale),
stop loss a 2 ATR, take profit al doppio della distanza dello stop, rischio 1% del conto (0,5% sulle cripto), mai vendite allo scoperto.
Ogni domenica prova nuove regole sul passato; finché nessuna supera l'esame severo, in "palestra" opera la migliore trovata (rottura dei massimi a 55 giorni, take profit 1:3, solo con il mercato USA in trend) per raccogliere dati. Sulle operazioni del bot non alza lo stop: sul passato tagliava i vincenti.
Il trend mensile compra a inizio mese i mercati saliti di più negli ultimi 6 mesi.

DATI DEL BOT:
$datiBot${giaPronto?.let { "\nINFORMAZIONI PRONTE (dati veri, usale per rispondere alla domanda esatta dell'utente, senza copiarle tutte):\n" + it.replace("**", "").take(1200) } ?: ""}
FONTI ONLINE:
${web.ifEmpty { "(nessuna)\n" }}"""
        val nomeModello = (nome(ctx) ?: "").lowercase()
        val prompt = when {
            "gemma" in nomeModello -> "<start_of_turn>user\n$sistema\n\nDomanda: $domanda<end_of_turn>\n<start_of_turn>model\n"
            else -> "<|im_start|>system\n$sistema<|im_end|>\n<|im_start|>user\n$domanda<|im_end|>\n<|im_start|>assistant\n"   // Qwen
        }
        // temperatura bassa: risposte più precise e meno fantasiose
        val risposta = try {
            val opz = LlmInferenceSession.LlmInferenceSessionOptions.builder().setTemperature(0.2f).setTopK(20).build()
            LlmInferenceSession.createFromOptions(motore, opz).use { ses -> ses.addQueryChunk(prompt); ses.generateResponse() }
        } catch (e: Throwable) { motore.generateResponse(prompt) }
        aggiustaAccenti(risposta.substringBefore("<|im_end|>").substringBefore("<end_of_turn>").substringBefore("<|im_start|>").trim())
    }
}

/** I modelli piccoli a volte "rompono" le lettere accentate (es. "succederÃ " invece di "succederà"): le ricompongo. */
fun aggiustaAccenti(t: String): String {
    if ('Ã' !in t && 'Â' !in t) return t
    val sb = StringBuilder()
    var i = 0
    while (i < t.length) {
        val ch = t[i]
        if (ch == 'Ã') {
            val nx = t.getOrNull(i + 1)
            when {
                nx != null && nx.code in 0x80..0xBF -> { sb.append((0xC0 + nx.code - 0x80).toChar()); i += 2 }   // es. Ã¨ -> è, Ã  -> à
                nx != null && nx.code in 0x100..0x24F -> { sb.append('à'); i += 2 }                                   // simbolo strano dopo Ã
                else -> { sb.append('à'); i += 1 }
            }
            continue
        }
        if (ch == 'Â' && i + 1 < t.length && t[i + 1].code in 0xA0..0xBF) { i++; continue }
        sb.append(ch); i++
    }
    return sb.toString()
}
