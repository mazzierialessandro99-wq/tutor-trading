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
    var dialogo by remember { mutableStateOf(false) }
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
            TitoloSezione(if (se.colore() == Colore.VERDE) "Su Capital.com, passo per passo" else "Esercizio: se fosse verde")
            Scheda {
                listOf("Cerca" to "${m.nomeCapital} e tocca Compra", "Quantità (Contratti)" to quote(q),
                       "Stop-loss" to "Livello di prezzo ${prezzo(se.ultimo - scelto.distanza)}", "Take profit" to "Livello di prezzo ${prezzo(tp)}",
                       "Controlla" to "che in alto ci sia scritto Demo, poi conferma").forEachIndexed { k, (a, b) ->
                    Row(Modifier.padding(vertical = 6.dp)) {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(c.acc.copy(alpha = .15f)), contentAlignment = Alignment.Center) {
                            Text("${k + 1}", style = Testo.piccolo.copy(fontWeight = FontWeight.Bold), color = c.acc)
                        }
                        Column(Modifier.padding(start = 10.dp)) { Text(a, style = Testo.voce.copy(fontSize = 14.sp), color = c.testo); Text(b, style = Testo.corpo, color = c.testo2) }
                    }
                }
            }
        }
        item {
            Button({ dialogo = true }, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                   colors = ButtonDefaults.buttonColors(containerColor = c.acc)) {
                Text("Apri ${m.nome} sul Demo", style = Testo.voce, color = c.bg)
            }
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
    if (dialogo) {
        val se = serie
        if (se != null) DialogoOrdine(s, m, se, metodiStop(se).let { l -> l.firstOrNull { it.chiave == metodoScelto } ?: l.firstOrNull { it.consigliato } ?: l.first() },
                                      rischioPct, parere(se, m.ticker, s.memoria?.palestra?.any { mercatoDi(it) == m } == true)) { dialogo = false }
    }
}

@Composable
fun DialogoOrdine(s: Stato, m: Mercato, se: Serie, metodo: MetodoStop, rischioPct: Double, par: Parere, chiudi: () -> Unit) {
    val c = C
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var stato by remember { mutableStateOf("") }
    var capito by remember { mutableStateOf(par.emoji == "👍") }
    var lavoro by remember { mutableStateOf(false) }
    val chiavi = remember { Chiavi.leggi(ctx) }
    val capitale = s.piano?.capitale ?: 100000.0
    AlertDialog(onDismissRequest = chiudi, containerColor = c.surf,
        title = { Text("Apri ${m.nome} sul Demo", style = Testo.voce.copy(fontSize = 18.sp), color = c.testo) },
        text = {
            Column {
                if (chiavi == null) {
                    TestoRicco("Per aprire operazioni dall'app servono le chiavi di Capital.com: vai in **Altro → Opzioni** e inseriscile. " +
                               "Restano cifrate solo su questo telefono e l'app usa **solo il conto Demo**.")
                } else {
                    val dist = metodo.distanza
                    TestoRicco("Compri circa **${quote(quantita(capitale * rischioPct / 100, s.cambio(m.valuta), dist))}** a circa **${prezzo(se.ultimo)}**.\n" +
                               "Stop loss **${prezzo(se.ultimo - dist)}** · take profit **${prezzo(se.ultimo + RR * dist)}**.\n" +
                               "Se va male **−${num(capitale * rischioPct / 100, 0)} €**, se va bene **+${num(capitale * rischioPct / 100 * RR, 0)} €**.")
                    if (par.emoji != "👍") Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Checkbox(capito, { capito = it })
                        Text("Il bot dice di aspettare: ho capito e la apro lo stesso (esercizio)", style = Testo.piccolo, color = c.testo2)
                    }
                    if (stato.isNotEmpty()) Text(stato, style = Testo.corpo, color = c.acc, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            if (chiavi != null) TextButton(enabled = capito && !lavoro, onClick = {
                lavoro = true; stato = "Mi collego a Capital.com…"
                scope.launch {
                    try {
                        val br = CapitalDemo(chiavi.first, chiavi.second, chiavi.third)
                        br.accedi()
                        val st = br.trova(m) ?: throw CapitalErrore("Non trovo ${m.nome} su Capital.com.")
                        if (!st.aperto) throw CapitalErrore("In questo momento il mercato è chiuso su Capital.com.")
                        val cambio = if (st.valuta == "EUR") 1.0 else s.eurusd
                        val dist = maxOf(metodo.distanza, st.minDistanza)
                        val size = minOf(arrotondaSize(capitale * rischioPct / 100 * cambio / dist, st.passo), st.maxSize)
                        if (size < st.minSize) throw CapitalErrore("La quantità minima di Capital.com farebbe rischiare più di quanto hai scelto.")
                        val dec = if (st.offer < 10) 5 else 2
                        fun arr(x: Double) = Math.round(x * Math.pow(10.0, dec.toDouble())) / Math.pow(10.0, dec.toDouble())
                        val livello = br.compra(st.epic, size, arr(st.offer - dist), arr(st.offer + RR * dist))
                        stato = "✅ Fatto! Operazione aperta a ${prezzo(if (livello > 0) livello else st.offer)}. La vedi in Home tra pochi minuti."
                    } catch (e: Exception) {
                        stato = "❌ ${e.message?.take(160)}"
                    } finally { lavoro = false }
                }
            }) { Text(if (lavoro) "Attendi…" else "Conferma e apri", color = c.acc) }
        },
        dismissButton = { TextButton(chiudi) { Text("Chiudi", color = c.muto) } })
}
