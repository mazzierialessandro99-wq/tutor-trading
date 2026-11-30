package it.tutortrading.app

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

// Regole del semaforo: le stesse del bot (logica.py)
const val EMA_PERIODO = 200
const val RSI_MIN = 30.0
const val RSI_MAX = 45.0
const val RSI_TIRATO = 70.0
const val DIST_MIN_EMA_ATR = 1.0
const val STOP_ATR = 2.0
const val RR = 2.0

enum class Colore { VERDE, GIALLO, ROSSO }

class Serie(val candele: List<Candela>) {
    val n = candele.size
    val close = DoubleArray(n) { candele[it].c }
    val ema = DoubleArray(n)
    val rsi = DoubleArray(n)
    val atr = DoubleArray(n)

    init {
        if (n > 0) {
            val a = 2.0 / (EMA_PERIODO + 1)
            ema[0] = close[0]
            for (i in 1 until n) ema[i] = a * close[i] + (1 - a) * ema[i - 1]
            // RSI e ATR con il metodo di Wilder (media esponenziale con alfa 1/14)
            val w = 1.0 / 14
            var g = 0.0; var p = 0.0
            rsi[0] = 50.0
            for (i in 1 until n) {
                val d = close[i] - close[i - 1]
                if (i == 1) { g = max(d, 0.0); p = max(-d, 0.0) } else { g = w * max(d, 0.0) + (1 - w) * g; p = w * max(-d, 0.0) + (1 - w) * p }
                rsi[i] = if (p == 0.0) 100.0 else 100 - 100 / (1 + g / p)
            }
            atr[0] = candele[0].h - candele[0].l
            for (i in 1 until n) {
                val c = candele[i]; val pc = close[i - 1]
                val tr = maxOf(c.h - c.l, abs(c.h - pc), abs(c.l - pc))
                atr[i] = w * tr + (1 - w) * atr[i - 1]
            }
        }
    }

    fun colore(i: Int = n - 1): Colore {
        if (close[i] < ema[i]) return Colore.ROSSO
        if (close[i] - ema[i] < DIST_MIN_EMA_ATR * atr[i]) return Colore.GIALLO
        if (rsi[i] in RSI_MIN..RSI_MAX && i > 0 && rsi[i] > rsi[i - 1]) return Colore.VERDE
        return Colore.GIALLO
    }

    val ultimo get() = close[n - 1]
    val variazione get() = if (n > 1) (close[n - 1] / close[n - 2] - 1) * 100 else 0.0

    /** Volatilità: l'ATR di oggi rispetto all'ultimo anno (in % del prezzo). */
    val volatilita: String get() {
        if (n < 260) return "normale"
        val pcts = (n - 252 until n).map { atr[it] / close[it] }.sorted()
        val oggi = atr[n - 1] / close[n - 1]
        return when { oggi >= pcts[(pcts.size * .8).toInt()] -> "alta"; oggi <= pcts[(pcts.size * .2).toInt()] -> "bassa"; else -> "normale" }
    }

    fun volAnnua(giorni: Int = 63): Double {
        if (n < giorni + 2) return .3
        val r = (n - giorni until n).map { close[it] / close[it - 1] - 1 }
        val m = r.average()
        return sqrt(r.sumOf { (it - m) * (it - m) } / (r.size - 1)) * sqrt(252.0)
    }

    fun minimo(giorni: Int) = (max(0, n - giorni) until n).minOf { candele[it].l }
}

fun sintesi(s: Serie): String {
    val i = s.n - 1
    return when (s.colore()) {
        Colore.ROSSO -> "Trend negativo: il prezzo è sotto la sua media di 200 giorni. Qui non si compra."
        Colore.VERDE -> "Occasione di acquisto: trend positivo e una pausa che sta finendo."
        Colore.GIALLO -> when {
            s.close[i] - s.ema[i] < DIST_MIN_EMA_ATR * s.atr[i] -> "Trend incerto: il prezzo è troppo vicino alla sua media di 200 giorni."
            s.rsi[i] >= RSI_TIRATO -> "Trend positivo ma il prezzo è salito tanto e in fretta: meglio non inseguirlo."
            s.rsi[i] < RSI_MIN -> "Trend positivo ma sta cadendo forte: non è una semplice pausa."
            s.rsi[i] in RSI_MIN..RSI_MAX -> "Trend positivo e pausa in corso: si aspetta che riparta."
            else -> "Trend positivo ma nessuna pausa: l'ingresso sarebbe lontano dallo stop."
        }
    }
}

/** Evento che consiglia di NON aprire oggi (decisioni della Fed). I conti trimestrali li controlla il bot. */
fun eventoVicino(ticker: String, oggi: LocalDate = LocalDate.now(ROMA)): String? {
    if (ticker !in SENSIBILI_FED) return null
    for (d in DATE_FED) {
        val f = LocalDate.parse(d)
        val giorni = java.time.temporal.ChronoUnit.DAYS.between(oggi, f)
        if (giorni in 0..1) return "la Fed decide sui tassi il ${f.dayOfMonth}/${f.monthValue}: il mercato può fare salti improvvisi"
    }
    return null
}

data class Parere(val emoji: String, val titolo: String, val colore: Colore, val pro: List<String>, val contro: List<String>)

fun parere(s: Serie, ticker: String, botQui: Boolean): Parere {
    val i = s.n - 1
    val pro = mutableListOf<String>(); val contro = mutableListOf<String>()
    val sopra = (s.close[i] / s.ema[i] - 1) * 100
    (if (sopra > 0) pro else contro).add("Trend ${if (sopra > 0) "positivo" else "negativo"}: prezzo ${if (sopra > 0) "sopra" else "sotto"} la media di 200 giorni del ${num(abs(sopra), 1)}%.")
    val r = s.rsi[i]
    when {
        r in RSI_MIN..RSI_MAX -> pro.add("RSI ${r.toInt()}: il prezzo ha fatto una pausa, è il momento che il bot cerca.")
        r >= RSI_TIRATO -> contro.add("RSI ${r.toInt()}: è salito tanto e in fretta, spesso poi ritraccia. Comprare ora è inseguire.")
        r < RSI_MIN -> contro.add("RSI ${r.toInt()}: sta ancora cadendo forte, non è una semplice pausa.")
        else -> contro.add("RSI ${r.toInt()}: nessuna pausa in corso, l'ingresso sarebbe lontano dallo stop.")
    }
    if (sopra > 0 && s.close[i] - s.ema[i] < DIST_MIN_EMA_ATR * s.atr[i]) contro.add("Il prezzo è troppo vicino alla media di 200 giorni: lì i segnali sono spesso falsi.")
    val ev = eventoVicino(ticker)
    if (ev != null) contro.add("📅 ${ev.replaceFirstChar { it.uppercase() }}.")
    if (s.volatilita == "alta") contro.add("Volatilità alta: se entri, rischia la metà del solito (0,5%).")
    if (botQui) contro.add("Il bot ha già un'operazione aperta qui: aprirne un'altra raddoppia il rischio sullo stesso mercato.")
    val c = s.colore()
    return when {
        c == Colore.ROSSO -> Parere("⛔", "Da evitare oggi", Colore.ROSSO, pro, contro)
        c == Colore.VERDE && ev == null && !botQui -> Parere("👍", "Buona occasione secondo le regole", Colore.VERDE,
                                                             pro + "Tutte le regole del semaforo sono rispettate.", contro)
        else -> Parere("✋", "Meglio aspettare", Colore.GIALLO, pro, contro)
    }
}

data class MetodoStop(val chiave: String, val nome: String, val stop: Double, val distanza: Double, val perche: String,
                      val problema: String?, val consigliato: Boolean)

fun metodiStop(s: Serie): List<MetodoStop> {
    val i = s.n - 1; val p = s.close[i]; val atr = s.atr[i]
    val dAtr = STOP_ATR * atr
    val minimo = s.minimo(10)
    val dStr = p - (minimo - .25 * atr)
    val dPct = p * .05
    val strOk = dStr / atr in 1.5..3.5
    fun probl(d: Double) = when { d < atr -> "Troppo stretto: meno di un giorno di movimento normale, lo tocca il rumore."; d > 4 * atr -> "Molto largo: per rischiare lo stesso compri poche quote."; else -> null }
    return listOf(
        MetodoStop("atr", "Volatilità (2 ATR)", p - dAtr, dAtr, "Due giornate normali di movimento sotto il prezzo: fuori dal rumore quotidiano. È la regola del bot.", probl(dAtr), !strOk),
        MetodoStop("struttura", "Sotto il minimo recente", p - dStr, dStr, "Un po' sotto il prezzo più basso degli ultimi 10 giorni: se lo rompe, l'idea era sbagliata.", probl(dStr), strOk),
        MetodoStop("percentuale", "Percentuale fissa (5%)", p - dPct, dPct, "Semplice, ma non tiene conto di quanto si muove il mercato.", probl(dPct), false),
    ).filter { it.distanza > 0 }
}

/** Quante quote comprare perché, se scatta lo stop, la perdita sia la cifra scelta. */
fun quantita(rischioEuro: Double, cambio: Double, distanza: Double): Double = if (distanza > 0) rischioEuro * cambio / distanza else 0.0
