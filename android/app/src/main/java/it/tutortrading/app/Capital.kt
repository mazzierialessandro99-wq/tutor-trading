package it.tutortrading.app

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.floor
import kotlin.math.log10

/** Solo il conto DEMO di Capital.com: l'indirizzo è fisso, l'app non può toccare un conto reale. */
const val CAPITAL_DEMO = "https://demo-api-capital.backend-capital.com/api/v1"

class CapitalErrore(msg: String) : Exception(msg)

object Chiavi {
    private fun prefs(ctx: Context): SharedPreferences {
        val k = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        return EncryptedSharedPreferences.create(ctx, "chiavi_capital", k, EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                                                 EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    }
    fun leggi(ctx: Context): Triple<String, String, String>? = runCatching {
        val p = prefs(ctx)
        val a = p.getString("api", null); val e = p.getString("email", null); val w = p.getString("password", null)
        if (a.isNullOrBlank() || e.isNullOrBlank() || w.isNullOrBlank()) null else Triple(a, e, w)
    }.getOrNull()
    fun salva(ctx: Context, api: String, email: String, password: String) {
        prefs(ctx).edit().putString("api", api.trim()).putString("email", email.trim()).putString("password", password).apply()
    }
    fun cancella(ctx: Context) { prefs(ctx).edit().remove("api").remove("email").remove("password").apply() }
    fun leggiValore(ctx: Context, k: String): String? = prefs(ctx).getString(k, null)
    fun salvaValore(ctx: Context, k: String, v: String) { prefs(ctx).edit().putString(k, v).apply() }
}

data class StrumentoCapital(val epic: String, val nome: String, val valuta: String, val aperto: Boolean, val offer: Double,
                            val minSize: Double, val passo: Double, val maxSize: Double, val minDistanza: Double)

class CapitalDemo(private val api: String, private val email: String, private val password: String) {
    private var cst: String? = null
    private var token: String? = null

    private suspend fun chiama(metodo: String, percorso: String, corpo: JSONObject? = null, auth: Boolean = true): Pair<JSONObject, Map<String, String>> =
        withContext(Dispatchers.IO) {
            val c = URL(CAPITAL_DEMO + percorso).openConnection() as HttpURLConnection
            c.requestMethod = metodo
            c.connectTimeout = 15000; c.readTimeout = 20000
            c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("Accept", "application/json")
            if (auth) { c.setRequestProperty("CST", cst ?: ""); c.setRequestProperty("X-SECURITY-TOKEN", token ?: "") }
            else c.setRequestProperty("X-CAP-API-KEY", api)
            if (corpo != null) { c.doOutput = true; c.outputStream.use { it.write(corpo.toString().toByteArray()) } }
            val codice = c.responseCode
            val testo = (if (codice in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
            val h = mapOf("CST" to (c.getHeaderField("CST") ?: ""), "X-SECURITY-TOKEN" to (c.getHeaderField("X-SECURITY-TOKEN") ?: ""))
            c.disconnect()
            if (codice !in 200..299) throw CapitalErrore("$metodo $percorso → $codice ${testo.take(150)}")
            (if (testo.isBlank()) JSONObject() else JSONObject(testo)) to h
        }

    suspend fun accedi() {
        val (_, h) = chiama("POST", "/session", JSONObject().put("identifier", email).put("password", password).put("encryptedPassword", false), auth = false)
        cst = h["CST"]; token = h["X-SECURITY-TOKEN"]
        if (cst.isNullOrEmpty() || token.isNullOrEmpty()) throw CapitalErrore("Accesso non riuscito: controlla chiave API, email e password della chiave.")
    }

    /** Saldo del conto (preferisce quello predefinito). */
    suspend fun conto(): Pair<Double, String> {
        val (d, _) = chiama("GET", "/accounts")
        val a = d.optJSONArray("accounts") ?: throw CapitalErrore("Nessun conto trovato")
        val lista = (0 until a.length()).map { a.getJSONObject(it) }
        val c = lista.firstOrNull { it.optBoolean("preferred") } ?: lista.firstOrNull() ?: throw CapitalErrore("Nessun conto trovato")
        return (c.optJSONObject("balance")?.optDouble("balance", 0.0) ?: 0.0) to c.optString("currency", "EUR")
    }

    suspend fun strumento(epic: String): StrumentoCapital? = try {
        val (d, _) = chiama("GET", "/markets/$epic")
        val ins = d.getJSONObject("instrument"); val reg = d.optJSONObject("dealingRules") ?: JSONObject(); val snap = d.optJSONObject("snapshot") ?: JSONObject()
        fun v(k: String) = reg.optJSONObject(k)?.optDouble("value", 0.0) ?: 0.0
        StrumentoCapital(ins.optString("epic", epic), ins.optString("name", epic), ins.optString("currency", "USD"),
                         snap.optString("marketStatus") == "TRADEABLE", snap.optDouble("offer", 0.0), v("minDealSize").takeIf { it > 0 } ?: .01,
                         v("minSizeIncrement").takeIf { it > 0 } ?: v("minDealSize").takeIf { it > 0 } ?: .01,
                         v("maxDealSize").takeIf { it > 0 } ?: 1e9, v("minStopOrProfitDistance"))
    } catch (e: CapitalErrore) { null }

    suspend fun trova(m: Mercato): StrumentoCapital? {
        if (m.epic.isNotEmpty()) strumento(m.epic)?.let { return it }
        val trovati = mutableListOf<StrumentoCapital>()
        for (termine in listOf(m.cerca, m.nome.substringBefore(" (")).filter { it.isNotEmpty() }) {
            val (d, _) = chiama("GET", "/markets?searchTerm=" + URLEncoder.encode(termine, "UTF-8"))
            val a = d.optJSONArray("markets") ?: continue
            for (i in 0 until minOf(5, a.length())) {
                val s = strumento(a.getJSONObject(i).optString("epic")) ?: continue
                if (s.aperto) return s
                trovati.add(s)
            }
        }
        return trovati.firstOrNull()
    }

    /** Acquisto SEMPRE con stop loss e take profit. Restituisce il prezzo d'ingresso. */
    suspend fun compra(epic: String, size: Double, stop: Double, tp: Double): Double {
        val (d, _) = chiama("POST", "/positions", JSONObject().put("epic", epic).put("direction", "BUY").put("size", size)
            .put("guaranteedStop", false).put("stopLevel", stop).put("profitLevel", tp))
        val ref = d.optString("dealReference").ifEmpty { throw CapitalErrore("Ordine non accettato") }
        val (conf, _) = chiama("GET", "/confirms/$ref")
        if (conf.optString("dealStatus") != "ACCEPTED") throw CapitalErrore("Ordine rifiutato: ${conf.optString("reason", conf.optString("dealStatus"))}")
        return conf.optDouble("level", 0.0)
    }

    suspend fun ordineAttesa(epic: String, size: Double, livello: Double, stop: Double, tp: Double) {
        val (d, _) = chiama("POST", "/workingorders", JSONObject().put("epic", epic).put("direction", "BUY").put("size", size)
            .put("level", livello).put("type", "LIMIT").put("guaranteedStop", false).put("stopLevel", stop).put("profitLevel", tp))
        val ref = d.optString("dealReference").ifEmpty { throw CapitalErrore("Ordine non accettato") }
        val (conf, _) = chiama("GET", "/confirms/$ref")
        if (conf.optString("dealStatus") != "ACCEPTED") throw CapitalErrore("Ordine rifiutato: ${conf.optString("reason", conf.optString("dealStatus"))}")
    }
}

/** Arrotonda PER DIFETTO al passo consentito: mai più rischio di quello scelto. */
fun arrotondaSize(size: Double, passo: Double): Double {
    if (passo <= 0) return size
    val dec = if (passo < 1) maxOf(0, -floor(log10(passo)).toInt()) else 0
    val v = floor(size / passo + 1e-9) * passo
    return Math.round(v * Math.pow(10.0, dec.toDouble())) / Math.pow(10.0, dec.toDouble())
}
