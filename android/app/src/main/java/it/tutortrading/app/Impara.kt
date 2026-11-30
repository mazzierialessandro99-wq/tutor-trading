package it.tutortrading.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Le lezioni dal vivo: quelle salvate dal bot + quelle ricostruite dalle operazioni della Palestra aperte prima. */
fun lezioniDi(s: Stato): List<Lezione> {
    val m = s.memoria ?: return emptyList()
    val l = m.lezioni.toMutableList()
    for (p in m.palestra) {
        val mer = mercatoDi(p) ?: continue
        if (l.any { it.ticker == mer.ticker && kotlin.math.abs(it.livello - p.livello) < 1e-6 }) continue
        l.add(Lezione("pos_${p.epic}", mer.nome, mer.ticker, null, p.livello, p.stop ?: 0.0, p.tp ?: 0.0, p.size, null, mer.valuta,
                      null, null, null, null, null, null))
    }
    l.forEach { le ->
        val p = m.palestra.firstOrNull { mercatoDi(it)?.ticker == le.ticker && kotlin.math.abs(it.livello - le.livello) < le.livello * 1e-4 }
        le.upl = p?.upl; le.bid = p?.bid
    }
    return l
}

@Composable
fun PaginaImpara(s: Stato) {
    val aperta = s.lezioneAperta
    if (aperta != null) { LezioneDalVivo(s, aperta); return }
    val c = C
    var vista by remember { mutableStateOf("Dal vivo") }
    var aperto by remember { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 40.dp),
               verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Intestazione("", "Impara") }
        item { SceltaChip(listOf("Dal vivo", "Le basi", "I tuoi dubbi", "Guide"), vista) { vista = it; aperto = null } }
        if (vista == "Dal vivo") {
            val lez = lezioniDi(s)
            item { Text("Ogni operazione del bot spiegata passo per passo: perché adesso, dove sta lo stop, quanto ha comprato, dove incassa.",
                        style = Testo.corpo, color = c.muto) }
            if (lez.isEmpty()) item { Messaggio("Quando il bot apre un'operazione, qui compare la sua lezione.") }
            items(lez) { le ->
                Scheda(sfondo = Brush.linearGradient(listOf(c.acc.copy(alpha = .12f), c.surf.copy(alpha = .8f))), onClick = { s.lezioneAperta = le }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Logo(le.nome)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(le.nome, style = Testo.voce, color = c.testo)
                            val stato = when { le.esito != null -> "chiusa · ${euro(le.esito)}"; le.chiusa != null -> "chiusa"; else -> "in corso · ${euro(le.upl ?: 0.0)}" }
                            Text((le.ora?.let { "${it.dayOfMonth}/${it.monthValue} · " } ?: "") + stato, style = Testo.piccolo, color = c.muto)
                        }
                        Text("Impara ›", style = Testo.voce, color = c.acc)
                    }
                }
            }
        } else {
            val elenco = when (vista) { "Le basi" -> LE_BASI; "I tuoi dubbi" -> I_DUBBI; else -> LE_GUIDE }
            itemsIndexed(elenco) { i, (titolo, testo) ->
                Scheda(Modifier.animateContentSize(), onClick = { aperto = if (aperto == titolo) null else titolo }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(c.acc.copy(alpha = .15f)), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", style = Testo.piccolo.copy(fontWeight = FontWeight.Bold), color = c.acc)
                        }
                        Text(titolo, style = Testo.voce, color = c.testo, modifier = Modifier.weight(1f).padding(start = 12.dp))
                        Text(if (aperto == titolo) "–" else "+", style = Testo.voce, color = c.muto)
                    }
                    if (aperto == titolo) TestoRicco(testo, Modifier.padding(top = 10.dp))
                }
            }
        }
    }
}

@Composable
fun LezioneDalVivo(s: Stato, le: Lezione) {
    val c = C
    val mer = MERCATI.firstOrNull { it.ticker == le.ticker }
    val serie by produceState(s.serie[le.ticker], le.ticker) { value = s.serieDi(le.ticker) }
    var passo by remember { mutableIntStateOf(0) }
    var risposta by remember { mutableStateOf<Int?>(null) }
    val PASSI = listOf("Il segnale", "Perché adesso", "Lo stop loss", "Quanto comprare", "Dove incassare", "Su Capital.com", "Com'è andata")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 40.dp),
               verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("‹ Indietro", style = Testo.voce, color = c.acc, modifier = Modifier.padding(top = 10.dp).clickable { s.lezioneAperta = null }) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Logo(le.nome)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(le.nome, style = Testo.voce, color = c.testo)
                    Text("Lezione dal vivo" + (le.ora?.let { " · operazione del ${it.dayOfMonth}/${it.monthValue}/${it.year}" } ?: ""), style = Testo.piccolo, color = c.muto)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                PASSI.indices.forEach { k ->
                    Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(if (k <= passo) Brush.horizontalGradient(listOf(c.acc, c.acc2))
                                                                                         else Brush.horizontalGradient(listOf(c.surf2, c.surf2))))
                }
            }
        }
        item {
            Column {
                Text("PASSO ${passo + 1} DI ${PASSI.size}", style = Testo.sezione, color = c.acc)
                Text(PASSI[passo], style = Testo.titolo.copy(fontSize = 24.sp), color = c.testo)
            }
        }
        val se = serie
        if (se == null || se.n < EMA_PERIODO + 30) { item { Messaggio("Carico i prezzi…") }; return@LazyColumn }
        // il giorno dell'operazione (o l'ultimo giorno, se non lo sappiamo)
        val i0 = le.ora?.let { o -> (se.n - 1 downTo 0).firstOrNull { se.candele[it].t.atZone(ROMA).toLocalDate() <= o.toLocalDate() } } ?: (se.n - 1)
        val close0 = le.close ?: se.close[i0]; val ema0 = le.ema ?: se.ema[i0]; val rsi0 = le.rsi ?: se.rsi[i0]; val atr0 = le.atr ?: se.atr[i0]
        val rsiIeri = se.rsi[maxOf(0, i0 - 1)]
        val dist = if (le.stop > 0) le.livello - le.stop else 2 * atr0
        val rischio = le.rischio ?: (le.size * dist / s.cambio(le.valuta))
        item {
            AnimatedContent(passo, label = "passo") { p ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (p) {
                        0 -> {
                            val da = maxOf(0, i0 - 140); val a = minOf(se.n, i0 + 40)
                            Grafico(se.close.toList().subList(da, a), Modifier.fillMaxWidth().height(200.dp), seconda = se.ema.toList().subList(da, a), chiave = "l0")
                            Messaggio("Il semaforo di **${le.nome}** è diventato **verde** e il bot ha comprato a **${prezzo(le.livello)}**. " +
                                      "Il bot non indovina il futuro: segue regole scritte prima, provate su 3 anni di dati. Vediamo quali.")
                        }
                        1 -> {
                            val voci = listOf(
                                Triple(close0 > ema0, "Trend positivo", "Il prezzo (${prezzo(close0)}) era sopra la media di 200 giorni (${prezzo(ema0)}) del ${num((close0 / ema0 - 1) * 100, 1)}%."),
                                Triple((close0 - ema0) / atr0 >= DIST_MIN_EMA_ATR, "Lontano abbastanza dalla media", "Distanza ${num((close0 - ema0) / atr0, 1)} ATR (serve almeno 1): vicino alla media i segnali sono falsi."),
                                Triple(rsi0 in RSI_MIN..RSI_MAX, "Una pausa nel trend", "RSI ${rsi0.toInt()}: tra 30 e 45 il prezzo ha rifiatato senza crollare."),
                                Triple(rsi0 > rsiIeri, "La pausa stava finendo", "RSI da ${rsiIeri.toInt()} a ${rsi0.toInt()}: i compratori stavano tornando."),
                                Triple(true, "Rischio sotto controllo", "Al massimo l'1% del conto e meno di 10 operazioni insieme."),
                            )
                            Scheda {
                                voci.forEach { (ok, t, d) ->
                                    Row(Modifier.padding(vertical = 6.dp)) {
                                        Text(if (ok) "✓" else "✕", color = if (ok) c.su else c.giu, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                        Column(Modifier.padding(start = 10.dp)) { Text(t, style = Testo.voce.copy(fontSize = 14.sp), color = if (ok) c.su else c.giu); Text(d, style = Testo.corpo, color = c.testo2) }
                                    }
                                }
                            }
                            Text("Quando tutte le spunte sono verdi il semaforo è verde. Se ne manca una, si aspetta.", style = Testo.piccolo, color = c.muto)
                        }
                        2 -> {
                            val da = maxOf(0, i0 - 50)
                            Grafico(se.close.toList().subList(da, se.n), Modifier.fillMaxWidth().height(200.dp),
                                    linee = listOf(Linea(le.livello, c.muto, "ingresso"), Linea(le.stop, c.giu, "stop"), Linea(le.tp, c.su, "tp")), chiave = "l2")
                            Messaggio("Lo **stop loss** è a **${prezzo(le.stop)}**, cioè **${prezzo(dist)}** sotto l'ingresso: circa **2 × ATR** " +
                                      "(l'ATR, il movimento di una giornata normale, era ${prezzo(atr0)}). Così il rumore quotidiano non lo tocca; se il prezzo " +
                                      "arriva lì, l'idea era sbagliata e si esce con una perdita piccola e decisa prima.")
                        }
                        3 -> Messaggio("La quantità non si sceglie a sentimento: si parte da quanto si accetta di perdere.\n" +
                                       "- Rischio: 1% del conto ≈ **${num(rischio, 0)} €**\n- Quantità = rischio ÷ distanza dello stop = **${quote(le.size)}**\n" +
                                       "Così, se scatta lo stop, la perdita è sempre circa l'1% del conto. Stop più lontano = meno quote.")
                        4 -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Numerino("Se va male", "−${num(rischio, 0)} €", c.giu, Modifier.weight(1f))
                                Numerino("Se va bene", "+${num(rischio * RR, 0)} €", c.su, Modifier.weight(1f))
                            }
                            Messaggio("Il **take profit** è a **${prezzo(le.tp)}**: il doppio della distanza dello stop. Guadagnando il doppio di quanto si rischia, " +
                                      "basta vincere **circa 1 volta su 3** per non perdere: per questo il bot non chiude appena è in positivo.")
                        }
                        5 -> Messaggio("Così l'avresti aperta tu su Capital.com:\n- Cerca **${mer?.nomeCapital ?: le.nome}** e tocca **Compra**\n" +
                                       "- Quantità (Contratti): **${quote(le.size)}**\n- Stop-loss → Livello di prezzo **${prezzo(le.stop)}**\n" +
                                       "- Take profit → Livello di prezzo **${prezzo(le.tp)}**\n- Controlla che ci sia scritto **Demo**, poi conferma\n" +
                                       "Su questa operazione il bot ha già fatto tutto: non aprirne una uguale a mano.")
                        else -> {
                            if (le.esito != null) Messaggio("Operazione **chiusa** con **${euro(le.esito)}**. " +
                                (if (le.esito > 0) "È arrivata al take profit: le regole hanno funzionato." else "Lo stop ha fatto il suo lavoro: perdita piccola e decisa prima."))
                            else Scheda {
                                Text("Ancora aperta: adesso ${euro(le.upl ?: 0.0)}", style = Testo.voce, color = c.testo)
                                BarraLivelli(le.stop, le.tp, le.livello, le.bid ?: se.ultimo)
                            }
                            Text("METTITI ALLA PROVA", style = Testo.sezione, color = c.acc, modifier = Modifier.padding(top = 8.dp))
                            val meta = (le.stop + le.livello) / 2
                            Text("Il prezzo scende a ${prezzo(meta)}. Cosa fa il bot?", style = Testo.voce, color = c.testo)
                            listOf("Chiude subito per non perdere altro", "Non fa niente: lo stop è più in basso", "Compra ancora per abbassare il prezzo medio")
                                .forEachIndexed { k, o ->
                                    Row(Modifier.fillMaxWidth().clickable { risposta = k }, verticalAlignment = Alignment.CenterVertically) {
                                        RadioButton(risposta == k, { risposta = k }); Text(o, style = Testo.corpo, color = c.testo2)
                                    }
                                }
                            risposta?.let { r ->
                                Messaggio(if (r == 1) "✅ **Esatto!** Finché il prezzo non arriva allo stop (${prezzo(le.stop)}) l'operazione resta aperta: le oscillazioni in mezzo sono normali."
                                          else "❌ No: il bot segue il piano deciso prima. Esce solo allo stop o al take profit. Chiudere a metà o comprare ancora sono due errori classici.")
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (passo > 0) OutlinedButton({ passo-- }, Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(16.dp)) { Text("‹ Indietro", color = c.testo) }
                Button({ if (passo < PASSI.size - 1) passo++ else s.lezioneAperta = null }, Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(16.dp),
                       colors = ButtonDefaults.buttonColors(containerColor = c.acc)) {
                    Text(if (passo < PASSI.size - 1) "Avanti ›" else "Fine ✓", color = c.bg, style = Testo.voce)
                }
            }
        }
    }
}
