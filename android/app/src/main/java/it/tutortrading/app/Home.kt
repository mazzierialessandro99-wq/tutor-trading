package it.tutortrading.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

data class StatoBot(val etichetta: String, val colore: Colore, val frase: String)

fun statoBot(m: Memoria?, r: Ricerca?): StatoBot {
    if (m == null) return StatoBot("In avvio", Colore.GIALLO, "Sto leggendo la mia memoria…")
    val fermo = m.ultimoGiro == null || Duration.between(m.ultimoGiro, ZonedDateTime.now(ROMA)).toMinutes() > 75
    return when {
        fermo -> StatoBot("Fermo?", Colore.ROSSO, "Non do notizie da più di un'ora: il motore potrebbe essersi fermato.")
        m.pausa || m.modalita == "pausa" -> StatoBot("In pausa", Colore.GIALLO, "Sono in pausa: guardo i mercati ma non apro operazioni. Scrivi /riprendi su Telegram.")
        m.modalita == "automatica" && r?.promossa != null -> StatoBot("Opero sul Demo", Colore.VERDE, "Opero con la regola promossa dalla ricerca della settimana.")
        m.modalita == "automatica" -> StatoBot("Palestra sul Demo", Colore.VERDE, "Opero sul Demo la strategia migliore trovata dalla ricerca: rottura dei massimi a 55 giorni, take profit 1:3, solo con il mercato USA in trend. Ogni operazione è un esperimento.")
        else -> StatoBot("Solo avvisi", Colore.GIALLO, "Ti mando gli avvisi su Telegram: gli ordini li metti tu.")
    }
}

fun mercatoDi(p: Posizione): Mercato? {
    MERCATI.firstOrNull { it.epic.isNotEmpty() && it.epic == p.epic }?.let { return it }
    val n = p.nome.lowercase()
    return MERCATI.firstOrNull { m ->
        val k = m.nomeCapital.lowercase().split(" ").first()
        (k.length > 2 && n.contains(k)) || n.contains(m.nome.lowercase().split(" ", "(").first())
    }
}

@Composable
fun Intestazione(sopra: String, titolo: String, destra: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (sopra.isNotEmpty()) Text(sopra, style = Testo.piccolo.copy(fontWeight = FontWeight.SemiBold), color = C.muto)
            Text(titolo, style = Testo.titolo, color = C.testo)
        }
        destra?.invoke()
    }
}

@Composable
fun PillolaStato(st: StatoBot) {
    val c = C
    Row(Modifier.clip(CircleShape).background(c.surf.copy(alpha = .8f)).border(1.dp, c.bordo, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Pallino(c.semaforo(st.colore)); Larghezza(7.dp)
        Text(st.etichetta, style = Testo.piccolo.copy(fontWeight = FontWeight.SemiBold), color = c.testo2)
    }
}

/** Il numero che "conta" fino al saldo quando apri l'app. */
@Composable
fun NumeroCheConta(valore: Double) {
    val c = C
    val a = remember { Animatable((valore * .985).toFloat()) }
    LaunchedEffect(valore) { a.animateTo(valore.toFloat(), tween(1200, easing = FastOutSlowInEasing)) }
    val v = a.value.toDouble()
    val intero = num(floor(v), 0)
    val dec = num(v, 2).substringAfterLast(",")
    Row(verticalAlignment = Alignment.Bottom) {
        Text(intero, style = Testo.numeroGrande, color = c.testo)
        Text(",$dec €", style = Testo.numeroGrande.copy(fontSize = 22.sp), color = c.muto, modifier = Modifier.padding(bottom = 6.dp))
    }
}

@Composable
fun SchedaConto(m: Memoria) {
    val c = C
    val bordo = Brush.linearGradient(listOf(c.acc.copy(alpha = .55f), c.acc2.copy(alpha = .35f), c.bordo))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
        .background(Brush.linearGradient(listOf(c.acc.copy(alpha = if (c.scuro) .14f else .10f), c.surf.copy(alpha = .9f), c.acc2.copy(alpha = if (c.scuro) .16f else .08f))))
        .border(1.dp, bordo, RoundedCornerShape(26.dp)).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Conto Demo · Capital.com", style = Testo.piccolo, color = c.testo2, modifier = Modifier.weight(1f))
            Etichetta("DEMO", c.acc)
        }
        Distanza(6.dp)
        NumeroCheConta(m.saldo)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text((if (m.risultatoBot >= 0) "▲ " else "▼ ") + num(abs(m.risultatoBot)) + " € dal bot", style = Testo.voce, color = c.segno(m.risultatoBot))
            Larghezza(8.dp)
            Etichetta(pct(m.risultatoBot / m.partenza * 100), c.segno(m.risultatoBot))
        }
        val valori = m.storia.map { it.second - m.capitalePiano + m.partenza }
        if (valori.size >= 2) {
            Distanza(14.dp)
            Grafico(valori, Modifier.fillMaxWidth().height(130.dp), base = m.partenza)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text("– – partenza ${num(m.partenza, 0)} €", style = Testo.piccolo, color = c.muto, modifier = Modifier.weight(1f))
                Text("adesso", style = Testo.piccolo, color = c.muto)
            }
        }
    }
}

@Composable
fun Numerino(titolo: String, valore: String, colore: Color, modifier: Modifier) {
    Scheda(modifier) {
        Text(titolo.uppercase(), style = Testo.sezione.copy(fontSize = 10.sp), color = C.muto)
        Distanza(6.dp)
        Text(valore, style = Testo.numero.copy(fontSize = 16.sp), color = colore, maxLines = 1)
    }
}

@Composable
fun SchedaOperazione(p: Posizione, onClick: (() -> Unit)?) {
    val c = C
    val col = when (p.tipo) { "TUA" -> c.acc2; "BOT" -> c.acc; else -> c.giallo }
    Scheda(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Logo(p.nome)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(p.nome, style = Testo.voce, color = c.testo, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Etichetta(p.tipo, col); Larghezza(6.dp)
                    Text("${quote(p.size)} a ${prezzo(p.livello)}", style = Testo.piccolo, color = c.muto)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(euro(p.upl), style = Testo.numero, color = c.segno(p.upl))
                p.bid?.let { Text("ora ${prezzo(it)}", style = Testo.piccolo, color = c.muto) }
            }
        }
        BarraLivelli(p.stop, p.tp, p.livello, p.bid ?: p.livello)
        if (p.stop == null || p.tp == null) Text("⚠️ Manca ${if (p.stop == null) "lo stop loss" else "il take profit"}.", style = Testo.piccolo, color = c.giu,
                                                 modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
fun PaginaHome(s: Stato) {
    val c = C
    val m = s.memoria
    val oggi = ZonedDateTime.now(ROMA)
    val data = "${oggi.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ITALIAN).replaceFirstChar { it.uppercase() }} ${oggi.dayOfMonth} " +
        oggi.month.getDisplayName(TextStyle.FULL, Locale.ITALIAN)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 40.dp),
               verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Intestazione(data, "Il tuo conto") { PillolaStato(statoBot(m, s.ricerca)) } }
        s.aggiornatoAlle?.let { t -> item { Text("Aggiornato alle ${"%02d:%02d".format(t.hour, t.minute)} · tira giù per aggiornare", style = Testo.piccolo, color = c.muto) } }
        if (m == null) {
            item { Messaggio(s.erroreMemoria ?: "Carico il conto…") }
            return@LazyColumn
        }
        item { SchedaConto(m) }
        item {
            val inCorso = m.tutte.sumOf { it.upl }
            val q = if (m.obiettivoVero > m.partenza) ((m.saldo - m.partenza) / (m.obiettivoVero - m.partenza)).coerceIn(0.0, 1.0) else 0.0
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Numerino("In corso", euro(inCorso), c.segno(inCorso), Modifier.weight(1f))
                    Numerino("Oggi", euro(m.oggi), c.segno(m.oggi), Modifier.weight(1f))
                    Numerino("Obiettivo", "${(q * 100).toInt()}%", c.acc, Modifier.weight(1f))
                }
                Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(3.dp).clip(CircleShape).background(c.surf2)) {
                    Box(Modifier.fillMaxWidth(q.toFloat().coerceAtLeast(.015f)).height(3.dp).background(Brush.horizontalGradient(listOf(c.acc, c.acc2))))
                }
            }
        }
        if (m.tensione) item { Messaggio("🌩️ **Mercati in tensione**: l'indice della paura (VIX) è a ${num(m.vix ?: 0.0, 1)}. Guerre, crisi o notizie forti muovono i prezzi più del solito.") }
        item { TitoloSezione("Operazioni aperte", "${m.tutte.size}") }
        if (m.tutte.isEmpty()) item { Messaggio("Nessuna operazione aperta in questo momento.") }
        items(m.manuali + m.palestra + m.trend.sortedByDescending { it.upl }) { p ->
            val mer = mercatoDi(p)
            SchedaOperazione(p, if (mer != null) ({ s.apriMercato(mer) }) else null)
        }
        item { Box(Modifier.navigationBarsPadding()) }
    }
}
