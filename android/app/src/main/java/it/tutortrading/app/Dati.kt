package it.tutortrading.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

const val REPO_RAW = "https://raw.githubusercontent.com/mazzierialessandro99-wq/tutor-trading"
val ROMA: ZoneId = ZoneId.of("Europe/Rome")

/** Lettura HTTP semplice (niente librerie esterne). */
suspend fun scarica(url: String, intestazioni: Map<String, String> = emptyMap()): String = withContext(Dispatchers.IO) {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 15000
    c.readTimeout = 20000
    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) TutorTradingApp/3.10")
    intestazioni.forEach { (k, v) -> c.setRequestProperty(k, v) }
    try {
        val codice = c.responseCode
        val corpo = (if (codice in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
        if (codice !in 200..299) throw RuntimeException("HTTP $codice ${corpo.take(120)}")
        corpo
    } finally {
        c.disconnect()
    }
}

fun JSONObject.dbl(k: String): Double? = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
fun JSONObject.str(k: String): String? = if (has(k) && !isNull(k)) optString(k) else null

fun quando(iso: String?): ZonedDateTime? = try {
    if (iso == null) null else ZonedDateTime.parse(iso).withZoneSameInstant(ROMA)
} catch (e: Exception) {
    try { java.time.LocalDateTime.parse(iso).atZone(ROMA) } catch (e2: Exception) { null }
}

// ---------------------------------------------------------------- memoria del bot
data class Posizione(val nome: String, val epic: String, val size: Double, val livello: Double, val stop: Double?,
                     val tp: Double?, val upl: Double, val bid: Double?, val tipo: String)

data class Chiusa(val nome: String, val palestra: Boolean, val aperta: ZonedDateTime?, val chiusa: ZonedDateTime?, val euro: Double?)

data class Decisione(val ora: ZonedDateTime?, val mercato: String, val decisione: String, val motivo: String, val icona: String)

data class Lezione(val id: String, val nome: String, val ticker: String, val ora: ZonedDateTime?, val livello: Double,
                   val stop: Double, val tp: Double, val size: Double, val rischio: Double?, val valuta: String,
                   val atr: Double?, val ema: Double?, val rsi: Double?, val close: Double?, val esito: Double?,
                   val chiusa: ZonedDateTime?, var upl: Double? = null, var bid: Double? = null)

data class Memoria(
    val ultimoGiro: ZonedDateTime?, val modalita: String, val capitalePiano: Double, val obiettivo: Double, val base: Double?,
    val storia: List<Pair<ZonedDateTime, Double>>, val palestra: List<Posizione>, val trend: List<Posizione>,
    val manuali: List<Posizione>, val decisioni: List<Decisione>, val lezioni: List<Lezione>, val tensione: Boolean,
    val vix: Double?, val costiNotte: Double, val costiDal: String?, val costiPerStrumento: List<Pair<String, Double>>,
    val pesiTrend: Map<String, Double>, val pausa: Boolean, val chiuse: List<Chiusa> = emptyList(),
) {
    /** Saldo vero del conto = saldo di partenza del piano + quello che ha fatto il bot. */
    val partenza: Double get() = base ?: capitalePiano
    val attualePiano: Double get() = storia.lastOrNull()?.second ?: capitalePiano
    val risultatoBot: Double get() = attualePiano - capitalePiano
    val saldo: Double get() = partenza + risultatoBot
    val obiettivoVero: Double get() = if (capitalePiano > 0) partenza * obiettivo / capitalePiano else obiettivo
    val tutte: List<Posizione> get() = manuali + palestra + trend
    val oggi: Double get() {
        val limite = ZonedDateTime.now(ROMA).minusHours(24)
        val ieri = storia.lastOrNull { it.first <= limite }?.second ?: storia.firstOrNull()?.second ?: attualePiano
        return attualePiano - ieri
    }
}

private fun posizioni(a: JSONArray?, tipo: String): List<Posizione> {
    if (a == null) return emptyList()
    return (0 until a.length()).mapNotNull { i ->
        val o = a.optJSONObject(i) ?: return@mapNotNull null
        Posizione(o.str("nome") ?: "?", o.str("epic") ?: "", o.dbl("size") ?: 0.0, o.dbl("livello") ?: 0.0, o.dbl("stop"),
                  o.dbl("tp"), o.dbl("upl") ?: 0.0, o.dbl("bid"), tipo)
    }
}

fun leggiMemoria(testo: String): Memoria {
    val m = JSONObject(testo)
    val cap0 = m.dbl("capitale_piano") ?: 100000.0
    val storia = mutableListOf<Pair<ZonedDateTime, Double>>()
    m.optJSONArray("storia")?.let { a ->
        for (i in 0 until a.length()) {
            val r = a.optJSONArray(i) ?: continue
            val t = quando(r.optString(0)) ?: continue
            val v = r.optDouble(1)
            if (!v.isNaN() && kotlin.math.abs(v - cap0) < cap0 * .5) storia.add(t to v)
        }
    }
    val dec = mutableListOf<Decisione>()
    m.optJSONArray("decisioni")?.let { a ->
        for (i in a.length() - 1 downTo 0) {
            val o = a.optJSONObject(i) ?: continue
            dec.add(Decisione(quando(o.str("ora")), o.str("mercato") ?: "", o.str("decisione") ?: "", o.str("motivo") ?: "",
                              o.str("icona") ?: "•"))
        }
    }
    val lez = mutableListOf<Lezione>()
    m.optJSONArray("lezioni")?.let { a ->
        for (i in a.length() - 1 downTo 0) {
            val o = a.optJSONObject(i) ?: continue
            lez.add(Lezione(o.str("id") ?: "$i", o.str("nome") ?: "", o.str("ticker") ?: "", quando(o.str("ora")),
                            o.dbl("livello") ?: 0.0, o.dbl("stop") ?: 0.0, o.dbl("tp") ?: 0.0, o.dbl("size") ?: 0.0,
                            o.dbl("rischio_eur"), o.str("valuta") ?: "USD", o.dbl("atr"), o.dbl("ema"), o.dbl("rsi"),
                            o.dbl("close"), o.dbl("esito"), quando(o.str("chiusa"))))
        }
    }
    val cn = m.optJSONObject("costi_notte")
    val perStr = mutableListOf<Pair<String, Double>>()
    cn?.optJSONObject("per_strumento")?.let { o -> o.keys().forEach { k -> perStr.add(k to o.optDouble(k)) } }
    val pesi = mutableMapOf<String, Double>()
    m.optJSONObject("trend")?.optJSONObject("obiettivo")?.let { o -> o.keys().forEach { k -> pesi[k] = o.optDouble(k) } }
    return Memoria(
        ultimoGiro = quando(m.str("ultimo_giro")), modalita = m.str("modalita") ?: "", capitalePiano = cap0,
        obiettivo = m.dbl("obiettivo") ?: cap0 * 2, base = m.optJSONObject("obiettivo_traccia")?.dbl("base"), storia = storia,
        palestra = posizioni(m.optJSONArray("posizioni"), "BOT"), trend = posizioni(m.optJSONArray("posizioni_trend"), "TREND"),
        manuali = posizioni(m.optJSONArray("posizioni_manuali"), "TUA"), decisioni = dec, lezioni = lez,
        tensione = m.optBoolean("tensione", false), vix = m.dbl("vix"), costiNotte = cn?.dbl("totale") ?: 0.0,
        costiDal = cn?.str("dal"), costiPerStrumento = perStr.sortedBy { it.second }, pesiTrend = pesi,
        pausa = m.optBoolean("pausa", false),
        chiuse = m.optJSONArray("chiuse")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { o ->
            Chiusa(o.str("nome") ?: "", o.optBoolean("palestra", false), quando(o.str("aperta")), quando(o.str("chiusa")), o.dbl("euro")) } } ?: emptyList(),
    )
}

data class Ricerca(val data: String?, val promossa: String?, val righe: List<RigaRicerca>)
data class RigaRicerca(val strategia: String, val rr: Double, val pareggio: Boolean, val filtro: String, val pfBase: Double,
                       val pfMaiVisti: Double, val promossa: Boolean)

fun leggiRicerca(testo: String): Ricerca {
    val r = JSONObject(testo)
    val v = r.optJSONObject("vincitrice")
    val righe = mutableListOf<RigaRicerca>()
    r.optJSONArray("configurazioni")?.let { a ->
        for (i in 0 until a.length()) {
            val c = a.optJSONObject(i) ?: continue
            righe.add(RigaRicerca(c.optString("strategia"), c.optDouble("rr"), c.optBoolean("pareggio"), c.optString("filtro"),
                                  c.optJSONObject("base")?.optDouble("profit_factor") ?: 0.0,
                                  c.optJSONObject("mai_visti")?.optDouble("profit_factor") ?: 0.0, c.optBoolean("promossa")))
        }
    }
    return Ricerca(r.str("data"), v?.let { "${it.optString("strategia")} · TP 1:${it.optDouble("rr").toInt()}" }, righe)
}

data class Piano(val capitale: Double, val obiettivo: Double, val rischio: Double, val rischioCripto: Double, val maxAperte: Int,
                 val stopGiorno: Double, val stopMese: Double, val capitaleTrend: Double, val fasi: List<Triple<String, String, String>>)

fun leggiPiano(testo: String): Piano {
    val p = JSONObject(testo)
    val fasi = mutableListOf<Triple<String, String, String>>()
    p.optJSONArray("fasi")?.let { a ->
        for (i in 0 until a.length()) {
            val f = a.optJSONObject(i) ?: continue
            fasi.add(Triple("${f.optString("nome")} · ${f.optString("durata")}", f.optString("cosa"), f.optString("traguardo")))
        }
    }
    return Piano(p.optDouble("capitale", 100000.0), p.optDouble("obiettivo", 200000.0), p.optDouble("rischio_per_operazione", 1.0),
                 p.optDouble("rischio_cripto", .5), p.optInt("max_posizioni_aperte", 10), p.optDouble("stop_giornaliero_pct", 2.0),
                 p.optDouble("stop_mensile_pct", 8.0), p.optJSONObject("trend_mensile")?.optDouble("capitale", 50000.0) ?: 50000.0, fasi)
}

// ---------------------------------------------------------------- prezzi (Yahoo Finance)
data class Candela(val t: Instant, val o: Double, val h: Double, val l: Double, val c: Double)

suspend fun candele(ticker: String, range: String = "2y"): List<Candela> {
    val t = URLEncoder.encode(ticker, "UTF-8")
    var ultimoErrore: Exception? = null
    for (host in listOf("query1", "query2")) {
        try {
            val j = JSONObject(scarica("https://$host.finance.yahoo.com/v8/finance/chart/$t?range=$range&interval=1d&includePrePost=false"))
            val r = j.getJSONObject("chart").getJSONArray("result").getJSONObject(0)
            val ts = r.getJSONArray("timestamp")
            val q = r.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0)
            val o = q.getJSONArray("open"); val h = q.getJSONArray("high"); val l = q.getJSONArray("low"); val c = q.getJSONArray("close")
            val out = ArrayList<Candela>(ts.length())
            for (i in 0 until ts.length()) {
                if (o.isNull(i) || h.isNull(i) || l.isNull(i) || c.isNull(i)) continue
                out.add(Candela(Instant.ofEpochSecond(ts.getLong(i)), o.getDouble(i), h.getDouble(i), l.getDouble(i), c.getDouble(i)))
            }
            return out
        } catch (e: Exception) { ultimoErrore = e }
    }
    throw ultimoErrore ?: RuntimeException("prezzi non disponibili")
}

data class Notizia(val titolo: String, val fonte: String, val link: String, val ora: ZonedDateTime?)

suspend fun notizie(ticker: String): List<Notizia> = try {
    val j = JSONObject(scarica("https://query1.finance.yahoo.com/v1/finance/search?q=${URLEncoder.encode(ticker, "UTF-8")}&quotesCount=0&newsCount=6"))
    val a = j.optJSONArray("news") ?: JSONArray()
    (0 until a.length()).mapNotNull { i ->
        val n = a.optJSONObject(i) ?: return@mapNotNull null
        Notizia(n.optString("title"), n.optString("publisher"), n.optString("link"),
                n.optLong("providerPublishTime").takeIf { it > 0 }?.let { Instant.ofEpochSecond(it).atZone(ROMA) })
    }.filter { it.titolo.isNotBlank() }
} catch (e: Exception) { emptyList() }
