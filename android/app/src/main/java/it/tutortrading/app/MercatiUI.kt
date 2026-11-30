package it.tutortrading.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun PaginaMercati(s: Stato) {
    val aperto = s.mercatoAperto
    if (aperto != null) { DettaglioMercato(s, aperto); return }
    val c = C
    var filtro by remember { mutableStateOf("Tutti") }
    var cerca by remember { mutableStateOf("") }
    val pronti = MERCATI.mapNotNull { m -> s.serie[m.ticker]?.takeIf { it.n > EMA_PERIODO + 20 }?.let { m to it } }
    val ordine = mapOf(Colore.VERDE to 0, Colore.GIALLO to 1, Colore.ROSSO to 2)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 40.dp),
               verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Intestazione(if (s.caricando) "Carico i prezzi… ${s.serie.size}/${MERCATI.size}" else "${pronti.size} mercati · giornaliero", "Mercati") {
                Chip("Aggiorna") { s.serie.clear(); s.caricaMercati() }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Colore.entries.forEach { col ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(c.semaforo(col))); Larghezza(6.dp)
                        Text("${pronti.count { it.second.colore() == col }} ${mapOf(Colore.VERDE to "verdi", Colore.GIALLO to "gialli", Colore.ROSSO to "rossi")[col]}",
                             style = Testo.piccolo, color = c.testo2)
                    }
                }
            }
        }
        // le occasioni del giorno, da scorrere col dito
        item {
            LazyRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(pronti.sortedWith(compareBy({ ordine[it.second.colore()] }, { -abs(it.second.variazione) })).take(12)) { (m, se) ->
                    val col = c.semaforo(se.colore())
                    Column(Modifier.width(138.dp).clip(RoundedCornerShape(20.dp))
                        .background(Brush.verticalGradient(listOf(col.copy(alpha = .16f), c.surf.copy(alpha = .7f))))
                        .border(1.dp, col.copy(alpha = .35f), RoundedCornerShape(20.dp)).clickable { s.mercatoAperto = m }.padding(12.dp)) {
                        Logo(m.nome, col, 36.dp)
                        Distanza(8.dp)
                        Text(m.nome, style = Testo.voce.copy(fontSize = 13.sp), color = c.testo, maxLines = 1)
                        Sparkline(se.close.takeLast(60), Modifier.fillMaxWidth().height(30.dp).padding(vertical = 4.dp))
                        Text(prezzo(se.ultimo), style = Testo.numero, color = c.testo)
                        Text(pct(se.variazione), style = Testo.piccolo.copy(fontWeight = FontWeight.SemiBold), color = c.segno(se.variazione))
                    }
                }
            }
        }
        item { SceltaChip(listOf("Tutti", "Indici", "Azioni", "Materie prime", "Valute", "Cripto"), filtro) { filtro = it } }
        item {
            OutlinedTextField(cerca, { cerca = it }, Modifier.fillMaxWidth(), placeholder = { Text("Cerca un mercato…", style = Testo.corpo) },
                              singleLine = true, shape = RoundedCornerShape(16.dp), textStyle = Testo.corpo.copy(color = c.testo))
        }
        val vis = pronti.filter { (m, _) -> (filtro == "Tutti" || m.categoria == filtro) && (cerca.isBlank() || m.nome.contains(cerca, true)) }
            .sortedWith(compareBy({ ordine[it.second.colore()] }, { it.first.nome }))
        items(vis) { (m, se) ->
            Scheda(onClick = { s.mercatoAperto = m }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Logo(m.nome, c.semaforo(se.colore()))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(m.nome, style = Testo.voce, color = c.testo, maxLines = 1)
                        Text("${m.categoria} · RSI ${se.rsi[se.n - 1].toInt()}", style = Testo.piccolo, color = c.muto)
                    }
                    Sparkline(se.close.takeLast(60), Modifier.width(56.dp).height(26.dp))
                    Column(Modifier.padding(start = 10.dp), horizontalAlignment = Alignment.End) {
                        Text(prezzo(se.ultimo), style = Testo.numero, color = c.testo)
                        Text(pct(se.variazione), style = Testo.piccolo.copy(fontWeight = FontWeight.SemiBold), color = c.segno(se.variazione))
                    }
                }
            }
        }
        if (!s.caricando && s.mercatiFalliti > 0) item { Messaggio("${s.mercatiFalliti} mercati non si sono caricati: tocca **Aggiorna** per riprovare.") }
    }
}


@Composable
fun DettaglioMercato(s: Stato, m: Mercato) {
    val c = C
    val ctx = LocalContext.current
    val serie by produceState<Serie?>(s.serie[m.ticker], m.ticker) { value = s.serieDi(m.ticker) }
    val news by produceState(emptyList<Notizia>(), m.ticker) { value = notizie(m.ticker) }
    var periodo by remember { mutableStateOf("6M") }
    var metodoScelto by remember { mutableStateOf<String?>(null) }
    var rischioPct by remember { mutableStateOf(if (m.categoria == "Cripto") .5 else 1.0) }
    var ordine by remember { mutableStateOf<Ordine?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 40.dp),
               verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("‹ Mercati", style = Testo.voce, color = c.acc, modifier = Modifier.padding(top = 10.dp).clickable { s.mercatoAperto = null })
        }
        item {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Logo(m.nome, serie?.let { c.semaforo(it.colore()) })
                Column(Modifier.padding(start = 12.dp)) {
                    Text(m.nome, style = Testo.voce.copy(fontSize = 17.sp), color = c.testo)
                    Text("${m.nomeCapital} su Capital.com", style = Testo.piccolo, color = c.muto)
                }
            }
        }
        val se = serie
        if (se == null || se.n < EMA_PERIODO + 50) { item { Messaggio("Carico i prezzi di ${m.nome}…") }; return@LazyColumn }
        val i = se.n - 1
        val sim = if (m.valuta == "EUR") "€" else "$"
        item {
            Column {
                Text("$sim${prezzo(se.ultimo)}", style = Testo.numeroGrande.copy(fontSize = 38.sp), color = c.testo)
                Text((if (se.variazione >= 0) "▲ " else "▼ ") + num(abs(se.variazione)) + "% oggi", style = Testo.voce, color = c.segno(se.variazione))
            }
        }
        val botQui = s.memoria?.palestra?.any { mercatoDi(it) == m } == true
        val par = parere(se, m.ticker, botQui)
        item {
            val col = c.semaforo(par.colore)
            Scheda(bordo = col.copy(alpha = .7f), sfondo = Brush.linearGradient(listOf(col.copy(alpha = .14f), c.surf.copy(alpha = .8f)))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Robot(44.dp)
                    Column(Modifier.padding(start = 10.dp)) {
                        Text("Vuoi comprare? Il bot dice:", style = Testo.piccolo, color = c.muto)
                        Text("${par.emoji} ${par.titolo}", style = Testo.voce.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = col)
                    }
                }
                Distanza(8.dp)
                par.pro.forEach { Text("✓  $it", style = Testo.corpo, color = c.testo2, modifier = Modifier.padding(vertical = 3.dp)) }
                par.contro.forEach { Text("✕  $it", style = Testo.corpo, color = c.testo2, modifier = Modifier.padding(vertical = 3.dp)) }
            }
        }
        item {
            val giorni = mapOf("1M" to 22, "3M" to 64, "6M" to 128, "1A" to 252, "3A" to 756)[periodo] ?: 128
            val da = maxOf(0, se.n - giorni)
            val pos = s.memoria?.tutte?.filter { mercatoDi(it) == m } ?: emptyList()
            val linee = pos.flatMap { p -> listOfNotNull(Linea(p.livello, c.muto, "ingresso"), p.stop?.let { Linea(it, c.giu, "stop") }, p.tp?.let { Linea(it, c.su, "tp") }) }
            Column {
                SceltaChip(listOf("1M", "3M", "6M", "1A", "3A"), periodo) { periodo = it }
                Distanza(10.dp)
                Grafico(se.close.toList().subList(da, se.n), Modifier.fillMaxWidth().height(220.dp), seconda = se.ema.toList().subList(da, se.n),
                        linee = linee, chiave = periodo)
                Text("— prezzo   ┄ media di 200 giorni (EMA 200)" + if (linee.isNotEmpty()) "   ┄ ingresso, stop e take profit del bot" else "",
                     style = Testo.piccolo, color = c.muto, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            Scheda(bordo = c.semaforo(se.colore()).copy(alpha = .6f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pallino(c.semaforo(se.colore()), 12.dp); Larghezza(10.dp)
                    Text("Semaforo ${se.colore().name.lowercase()}", style = Testo.voce, color = c.semaforo(se.colore()))
                }
                Text(sintesi(se), style = Testo.corpo, color = c.testo2, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            val r = se.rsi[i]
            val rsiTxt = when { r < RSI_MIN -> "molto basso: sta cadendo forte"; r <= RSI_MAX -> "nella zona buona: il prezzo ha fatto una pausa"
                                r >= RSI_TIRATO -> "alto: è salito tanto, meglio non inseguirlo"; else -> "neutro: né pausa né eccesso" }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Numerino("RSI", "${r.toInt()}", c.testo, Modifier.weight(1f))
                    Numerino("ATR (1 giorno)", prezzo(se.atr[i]), c.testo, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Numerino("EMA 200", prezzo(se.ema[i]), c.testo, Modifier.weight(1f))
                    Numerino("Dalla EMA", pct((se.ultimo / se.ema[i] - 1) * 100, 1), c.segno(se.ultimo - se.ema[i]), Modifier.weight(1f))
                }
                Messaggio("**RSI ${r.toInt()}** → $rsiTxt. **ATR** → quanto si muove ${m.nome} in una giornata normale: lo stop si mette a 2 ATR. " +
                          "**EMA 200** → la direzione di fondo: sopra si può comprare, sotto no.")
            }
        }
        // stop loss, quantità e passi su Capital.com
        val metodi = metodiStop(se)
        val scelto = metodi.firstOrNull { it.chiave == metodoScelto } ?: metodi.firstOrNull { it.consigliato } ?: metodi.first()
        val capitale = s.piano?.capitale ?: 100000.0
        val rischioEuro = capitale * rischioPct / 100
        val cambio = s.cambio(m.valuta)
        val q = quantita(rischioEuro, cambio, scelto.distanza)
        val tp = se.ultimo + RR * scelto.distanza
        item { TitoloSezione("Dove mettere lo stop loss") }
        items(metodi) { me ->
            val on = me.chiave == scelto.chiave
            Scheda(bordo = if (on) c.acc else null, onClick = { metodoScelto = me.chiave }) {
                Row { Text(me.nome + if (me.consigliato) "  · consigliato" else "", style = Testo.voce, color = c.testo, modifier = Modifier.weight(1f))
                      Text("$sim${prezzo(me.stop)}", style = Testo.numero, color = c.giu) }
                Text("distanza ${prezzo(me.distanza)} (${num(me.distanza / se.atr[i], 1)} ATR)", style = Testo.piccolo, color = c.muto)
                Text(me.perche, style = Testo.corpo, color = c.testo2, modifier = Modifier.padding(top = 4.dp))
                me.problema?.let { Text(it, style = Testo.piccolo, color = c.giu, modifier = Modifier.padding(top = 4.dp)) }
            }
        }
        item {
            Column {
                TitoloSezione("Quanto vuoi rischiare?")
                SceltaChip(listOf("0,25%", "0,5%", "1%"), num(rischioPct, if (rischioPct == 1.0) 0 else if (rischioPct == .5) 1 else 2) + "%") {
                    rischioPct = mapOf("0,25%" to .25, "0,5%" to .5, "1%" to 1.0)[it] ?: 1.0
                }
                Text("Su ${num(capitale, 0)} €: se scatta lo stop perdi circa ${num(rischioEuro, 0)} €, se arriva il take profit guadagni circa ${num(rischioEuro * RR, 0)} €.",
                     style = Testo.piccolo, color = c.muto, modifier = Modifier.padding(top = 8.dp))
            }
        }
        item {
            PreparaOperazione(s, m, se, botQui, scelto, rischioEuro, capitale, cambio) { o -> ordine = o }
        }
        if (news.isNotEmpty()) {
            item { TitoloSezione("Notizie", "per informarti") }
            items(news) { n ->
                Scheda(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(n.link))) }) {
                    Text(n.titolo, style = Testo.voce.copy(fontSize = 14.sp), color = c.testo)
                    Text(n.fonte + (n.ora?.let { " · ${it.dayOfMonth}/${it.monthValue} ${"%02d".format(it.hour)}:${"%02d".format(it.minute)}" } ?: ""),
                         style = Testo.piccolo, color = c.muto)
                }
            }
        }
    }
    val sx = serie; val o = ordine
    if (sx != null && o != null) DialogoOrdine(s, m, sx, o) { ordine = null }
}

/** Cosa mandare a Capital.com: distanze dal prezzo (così valgono anche se il prezzo del CFD è un po' diverso da Yahoo). */
data class Ordine(val distStop: Double, val distTp: Double, val rischioEuro: Double, val limite: Double?, val controvoglia: Boolean)

@Composable
fun PreparaOperazione(s: Stato, m: Mercato, se: Serie, botQui: Boolean, consigliato: MetodoStop, rischioConsigliato: Double,
                      capitale: Double, cambio: Double, apri: (Ordine) -> Unit) {
    val c = C
    val p = se.ultimo
    val sim = if (m.valuta == "EUR") "€" else "$"
    fun dec(x: Double) = if (abs(x) < 10) 4 else 2
    fun txt(x: Double) = num(x, dec(x)).replace(".", "")
    fun leggi(t: String) = t.trim().let { if (',' in it) it.replace(".", "").replace(",", ".") else it }.toDoubleOrNull()
    var stopT by remember { mutableStateOf("") }
    var tpT by remember { mutableStateOf("") }
    var rischioT by remember { mutableStateOf("") }
    fun consigliati() {
        stopT = txt(p - consigliato.distanza); tpT = txt(p + RR * consigliato.distanza); rischioT = num(rischioConsigliato, 0).replace(".", "")
    }
    LaunchedEffect(consigliato.chiave, rischioConsigliato, m.ticker) { consigliati() }
    val stop = leggi(stopT); val tp = leggi(tpT); val rischio = leggi(rischioT)
    val v = controllaOperazione(se, m.ticker, botQui, m.categoria == "Cripto", capitale, cambio, stop, tp, rischio)
    val dist = if (stop != null) p - stop else 0.0
    val q = if (rischio != null && dist > 0) quantita(rischio, cambio, dist) else 0.0
    val impegno = q * p / cambio
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TitoloSezione("Prepara l'operazione", "il bot ti controlla")
        Messaggio("Ho già messo i **valori consigliati**. Puoi cambiarli: mentre scrivi ti dico se vanno bene. " +
                  "Il prezzo ora è **$sim${prezzo(p)}**.")
        Campo("Stop loss (prezzo)", stopT, if (stop != null && dist > 0) "Esci in perdita se scende di ${prezzo(dist)} (${num(dist / se.atr[se.n - 1], 1)} ATR). Consigliato: ${prezzo(p - consigliato.distanza)}"
              else "Il prezzo a cui esci se va male: deve stare SOTTO ${prezzo(p)}") { stopT = it }
        Campo("Take profit (prezzo)", tpT, if (tp != null && dist > 0 && tp > p) "Incassi se sale di ${prezzo(tp - p)}: ${num((tp - p) / dist, 1)} volte il rischio. Consigliato: 2 volte"
              else "Il prezzo a cui incassi: deve stare SOPRA ${prezzo(p)}") { tpT = it }
        Campo("Quanto rischi (€)", rischioT, "Quanto perdi se scatta lo stop. Massimo consigliato qui: ${num(capitale * v.rischioMaxPct / 100, 0)} € (${num(v.rischioMaxPct, 1)}% del conto)") { rischioT = it }
        if (q > 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Numerino("Quantità", quote(q), c.testo, Modifier.weight(1f))
            Numerino("Se va male", "−${num(rischio ?: 0.0, 0)} €", c.giu, Modifier.weight(1f))
            Numerino("Se va bene", "+${num((rischio ?: 0.0) * ((tp ?: p) - p) / dist, 0)} €", c.su, Modifier.weight(1f))
        }
        if (q > 0 && impegno > capitale * .3) Messaggio("Muovi circa **${num(impegno, 0)} €** di valore (il ${num(impegno / capitale * 100, 0)}% del conto) con la leva del CFD. " +
            "Non è un errore: conta il rischio, cioè lo stop. Ma ricordati che ogni notte c'è un piccolo costo.")
        Text("Consigliati", style = Testo.piccolo, color = c.acc, modifier = Modifier.clickable { consigliati() }.padding(4.dp))
        val col = c.semaforo(v.colore)
        Scheda(bordo = col.copy(alpha = .8f), sfondo = Brush.linearGradient(listOf(col.copy(alpha = .16f), c.surf.copy(alpha = .8f)))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Robot(40.dp)
                Column(Modifier.padding(start = 10.dp)) {
                    Text("Il verdetto del bot", style = Testo.piccolo, color = c.muto)
                    Text(v.titolo, style = Testo.voce.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = col)
                }
            }
            TestoRicco(v.spiega, Modifier.padding(top = 8.dp))
            v.male.forEach { TestoRicco("✕  $it", Modifier.padding(top = 6.dp)) }
            if (v.condizioni.isNotEmpty()) Text("Condizioni", style = Testo.voce.copy(fontSize = 14.sp), color = c.semaforo(Colore.GIALLO), modifier = Modifier.padding(top = 10.dp))
            v.condizioni.forEach { TestoRicco("→  $it", Modifier.padding(top = 6.dp)) }
            v.bene.forEach { TestoRicco("✓  $it", Modifier.padding(top = 6.dp)) }
        }
        val base = Ordine(dist, (tp ?: p) - p, rischio ?: 0.0, null, false)
        when (v.colore) {
            Colore.VERDE -> Pulsante("Apri ${m.nome} sul Demo") { apri(base) }
            Colore.GIALLO -> {
                v.prezzoAttesa?.let { lim -> Pulsante("Metti l'ordine in attesa a ${prezzo(lim)}") { apri(base.copy(limite = lim)) } }
                Pulsante("Apri subito lo stesso", secondario = true) { apri(base.copy(controvoglia = true)) }
            }
            Colore.ROSSO -> {
                if (v.soloImpostazioni) Pulsante("Usa i valori consigliati") { consigliati() }
                else Messaggio("Oggi qui **non si entra**. Torna quando il semaforo cambia: il bot ti avvisa su Telegram.")
            }
        }
        Text("Su Capital.com a mano", style = Testo.voce.copy(fontSize = 14.sp), color = c.testo, modifier = Modifier.padding(top = 8.dp))
        Text("Cerca ${m.nomeCapital} → Compra → Quantità ${quote(q)} → Stop-loss livello ${stop?.let { prezzo(it) } ?: "?"} → " +
             "Take profit livello ${tp?.let { prezzo(it) } ?: "?"} → controlla che in alto ci sia scritto Demo → conferma.",
             style = Testo.corpo, color = c.testo2)
    }
}

@Composable
private fun Campo(et: String, valore: String, aiuto: String, cambia: (String) -> Unit) {
    val c = C
    Column {
        OutlinedTextField(valore, cambia, label = { Text(et) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(14.dp))
        Text(aiuto, style = Testo.piccolo, color = c.muto, modifier = Modifier.padding(start = 4.dp, top = 3.dp))
    }
}

@Composable
fun Pulsante(testo: String, secondario: Boolean = false, azione: () -> Unit) {
    val c = C
    if (secondario) TextButton(azione, Modifier.fillMaxWidth()) { Text(testo, style = Testo.voce, color = c.muto) }
    else Button(azione, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.acc)) { Text(testo, style = Testo.voce, color = c.bg) }
}

@Composable
fun DialogoOrdine(s: Stato, m: Mercato, se: Serie, o: Ordine, chiudi: () -> Unit) {
    val c = C
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var stato by remember { mutableStateOf("") }
    var capito by remember { mutableStateOf(!o.controvoglia) }
    var lavoro by remember { mutableStateOf(false) }
    var fatto by remember { mutableStateOf(false) }
    val chiavi = remember { Chiavi.leggi(ctx) }
    val entra = o.limite ?: se.ultimo
    AlertDialog(onDismissRequest = chiudi, containerColor = c.surf,
        title = { Text(if (o.limite != null) "Ordine in attesa su ${m.nome}" else "Apri ${m.nome} sul Demo", style = Testo.voce.copy(fontSize = 18.sp), color = c.testo) },
        text = {
            Column {
                if (chiavi == null) {
                    TestoRicco("Per aprire operazioni dall'app servono le chiavi di Capital.com: vai in **Altro → Opzioni** e inseriscile. " +
                               "Restano cifrate solo su questo telefono e l'app usa **solo il conto Demo**.")
                } else {
                    TestoRicco((if (o.limite != null) "Compri **solo se il prezzo scende a ${prezzo(entra)}**. Se non ci arriva, non succede nulla: l'ordine resta in attesa e puoi cancellarlo da Capital.com.\n"
                                else "Compri ora a circa **${prezzo(entra)}**.\n") +
                               "Stop loss **${prezzo(entra - o.distStop)}** · take profit **${prezzo(entra + o.distTp)}**.\n" +
                               "Se va male **−${num(o.rischioEuro, 0)} €**, se va bene **+${num(o.rischioEuro * o.distTp / o.distStop, 0)} €**.")
                    if (o.controvoglia) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Checkbox(capito, { capito = it })
                        Text("Il bot dice di rispettare le condizioni: ho capito e apro lo stesso", style = Testo.piccolo, color = c.testo2)
                    }
                    if (stato.isNotEmpty()) Text(stato, style = Testo.corpo, color = c.acc, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            if (chiavi != null && !fatto) TextButton(enabled = capito && !lavoro, onClick = {
                lavoro = true; stato = "Mi collego a Capital.com…"
                scope.launch {
                    try {
                        val br = CapitalDemo(chiavi.first, chiavi.second, chiavi.third)
                        br.accedi()
                        val st = br.trova(m) ?: throw CapitalErrore("Non trovo ${m.nome} su Capital.com.")
                        if (o.limite == null && !st.aperto) throw CapitalErrore("In questo momento il mercato è chiuso su Capital.com: puoi mettere un ordine in attesa, oppure riprova quando apre.")
                        val cambio = if (st.valuta == "EUR") 1.0 else s.eurusd
                        // il CFD può avere un prezzo un po' diverso da Yahoo: tengo le stesse proporzioni
                        val k = if (se.ultimo > 0 && st.offer > 0) st.offer / se.ultimo else 1.0
                        val dStop = maxOf(o.distStop * k, st.minDistanza)
                        val dTp = maxOf(o.distTp * k, st.minDistanza)
                        val size = minOf(arrotondaSize(o.rischioEuro * cambio / dStop, st.passo), st.maxSize)
                        if (size < st.minSize) throw CapitalErrore("La quantità minima di Capital.com farebbe rischiare più di quanto hai scelto: alza il rischio o scegli un altro mercato.")
                        val dec = if (st.offer < 10) 5 else 2
                        fun arr(x: Double) = Math.round(x * Math.pow(10.0, dec.toDouble())) / Math.pow(10.0, dec.toDouble())
                        if (o.limite != null) {
                            val liv = arr(o.limite * k)
                            br.ordineAttesa(st.epic, size, liv, arr(liv - dStop), arr(liv + dTp))
                            stato = "✅ Ordine in attesa messo a ${prezzo(liv)}. Se il prezzo ci arriva, l'operazione si apre da sola con stop e take profit."
                        } else {
                            val livello = br.compra(st.epic, size, arr(st.offer - dStop), arr(st.offer + dTp))
                            stato = "✅ Fatto! Operazione aperta a ${prezzo(if (livello > 0) livello else st.offer)}. Tra poco il bot la controlla e ti scrive su Telegram."
                        }
                        fatto = true
                    } catch (e: Exception) {
                        stato = "❌ ${e.message?.take(160)}"
                    } finally { lavoro = false }
                }
            }) { Text(if (lavoro) "Attendi…" else "Conferma", color = c.acc) }
        },
        dismissButton = { TextButton(chiudi) { Text(if (fatto) "Chiudi" else "Annulla", color = c.muto) } })
}
