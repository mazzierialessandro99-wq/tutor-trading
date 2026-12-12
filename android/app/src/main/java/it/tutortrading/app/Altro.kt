package it.tutortrading.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PaginaAltro(s: Stato) {
    val c = C
    var vista by remember { mutableStateOf("Piano") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 40.dp),
               verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Intestazione("", "Altro") }
        item { SceltaChip(listOf("Piano", "Trend", "Costi", "Ricerca", "Opzioni"), vista) { vista = it } }
        when (vista) {
            "Piano" -> {
                val p = s.piano
                if (p == null) item { Messaggio("Carico il piano…") } else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Numerino("Capitale", "${num(p.capitale, 0)} €", c.testo, Modifier.weight(1f))
                                Numerino("Obiettivo", "${num(p.obiettivo, 0)} €", c.acc, Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Numerino("Rischio", "${num(p.rischio, 0)}% · cripto ${num(p.rischioCripto, 1)}%", c.testo, Modifier.weight(1f))
                                Numerino("Max aperte", "${p.maxAperte}", c.testo, Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Numerino("Stop giorno", "−${num(p.stopGiorno, 0)}%", c.giu, Modifier.weight(1f))
                                Numerino("Stop mese", "−${num(p.stopMese, 0)}%", c.giu, Modifier.weight(1f))
                            }
                        }
                    }
                    item { TitoloSezione("Il percorso") }
                    items(p.fasi) { (t, cosa, traguardo) -> Scheda { Text(t, style = Testo.voce, color = c.testo); Distanza(4.dp)
                        Text(cosa, style = Testo.corpo, color = c.testo2); Distanza(4.dp); Text("🎯 $traguardo", style = Testo.piccolo, color = c.muto) } }
                }
            }
            "Trend" -> {
                val m = s.memoria
                val upl = m?.trend?.sumOf { it.upl } ?: 0.0
                item {
                    Scheda {
                        Row { Text("${m?.trend?.size ?: 0} mercati · in corso", style = Testo.voce, color = c.testo, modifier = Modifier.weight(1f))
                              Text(euro(upl), style = Testo.numero, color = c.segno(upl)) }
                        Distanza(8.dp)
                        TestoRicco("Il primo giorno di ogni mese il bot tiene i mercati che salgono da **6 mesi** (con ${num(s.piano?.capitaleTrend ?: 50000.0, 0)} € dedicati), " +
                                   "di più su quelli calmi e di meno su quelli agitati. Esce a inizio mese se il trend si gira, o prima se tocca stop o take profit. " +
                                   "Nei test su 10 anni è l'unica idea con un vantaggio solido, ma solo con ETF o azioni vere (con i CFD le commissioni notturne se lo mangiano).")
                    }
                }
                val nomi = MERCATI.associate { it.ticker to it.nome }
                items((m?.pesiTrend ?: emptyMap()).entries.sortedByDescending { it.value }.take(30)) { (t, w) ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) {
                        Text(nomi[t] ?: t, style = Testo.corpo, color = c.testo2, modifier = Modifier.weight(1f))
                        Text("${num(w * 100, 1)}%", style = Testo.numero, color = c.testo)
                    }
                }
            }
            "Costi" -> {
                val m = s.memoria
                if (m == null) item { Messaggio("Carico…") } else {
                    val costo = -m.costiNotte
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Numerino("Con i CFD (com'è)", euro(m.risultatoBot), c.segno(m.risultatoBot), Modifier.weight(1f))
                            Numerino("Con ETF / azioni vere", euro(m.risultatoBot + costo), c.segno(m.risultatoBot + costo), Modifier.weight(1f))
                        }
                    }
                    item {
                        Messaggio("Commissioni notturne pagate${m.costiDal?.let { " dal $it" } ?: ""}: **${num(costo)} €**.\n" +
                                  "Con un CFD le posizioni sono comprate \"a prestito\" e ogni notte si pagano gli interessi (circa il 9% l'anno); con ETF o azioni vere no. " +
                                  "Le tasse sui guadagni (26%) qui non sono contate.")
                    }
                    item { TitoloSezione("Le più care") }
                    items(m.costiPerStrumento.take(10)) { (n, v) ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) { Text(n, style = Testo.corpo, color = c.testo2, modifier = Modifier.weight(1f))
                            Text("${num(-v)} €", style = Testo.numero, color = c.giu) }
                    }
                }
            }
            "Ricerca" -> {
                val r = s.ricerca
                item {
                    Messaggio(if (r?.promossa != null) "✅ **Regola promossa**: ${r.promossa}." else "**Nessuna regola promossa.** Con i costi veri nessuna combinazione ha un vantaggio " +
                              "affidabile anche sui mercati mai visti: per questo il bot è in Palestra e opera la migliore trovata (rottura 55 giorni, take profit 1:3, con trend USA), per studiare.\nRicerca del ${r?.data?.take(10) ?: "?"} · si ripete ogni domenica.")
                }
                item { Text("PF = profit factor: guadagni ÷ perdite. Sopra 1,2 su entrambi i gruppi la regola viene promossa.", style = Testo.piccolo, color = c.muto) }
                items(r?.righe?.sortedByDescending { it.pfMaiVisti }?.take(20) ?: emptyList()) { x ->
                    Scheda {
                        Text("${x.strategia.replace("_", " ")} · TP 1:${x.rr.toInt()} · ${x.filtro}${if (x.pareggio) " · pareggio" else ""}", style = Testo.voce.copy(fontSize = 13.sp), color = c.testo)
                        Text("PF 20 mercati ${num(x.pfBase)} · mai visti ${num(x.pfMaiVisti)}${if (x.promossa) " · ✅" else ""}", style = Testo.piccolo, color = c.muto)
                    }
                }
            }
            else -> item { Opzioni() }
        }
    }
}

@Composable
fun Opzioni() {
    val c = C
    val ctx = LocalContext.current
    val salvate = remember { Chiavi.leggi(ctx) }
    var api by remember { mutableStateOf("") }; var email by remember { mutableStateOf(salvate?.second ?: "") }; var pw by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TitoloSezione("Capital.com (solo conto Demo)")
        Messaggio("Servono per aprire operazioni dall'app. Restano **cifrate solo su questo telefono** e l'app usa **solo il conto Demo**. " +
                  (if (salvate != null) "✅ Chiavi già salvate." else "Non ancora inserite."))
        OutlinedTextField(api, { api = it }, Modifier.fillMaxWidth(), label = { Text("Chiave API") }, singleLine = true,
                          visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(14.dp))
        OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true,
                          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), shape = RoundedCornerShape(14.dp))
        OutlinedTextField(pw, { pw = it }, Modifier.fillMaxWidth(), label = { Text("Password della chiave") }, singleLine = true,
                          visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(14.dp))
        var collego by remember { mutableStateOf(false) }
        var collegamento by remember { mutableStateOf("") }
        fun prova(a: String, e: String, p: String, salva: Boolean) {
            collego = true; collegamento = "Mi collego a Capital.com…"
            scope.launch {
                collegamento = try {
                    val br = CapitalDemo(a.trim(), e.trim(), p)
                    br.accedi()
                    val (saldo, valuta) = br.conto()
                    if (salva) { Chiavi.salva(ctx, a.trim(), e.trim(), p); api = ""; pw = "" }
                    "✅ Collegato al conto Demo · saldo ${num(saldo, 2)} ${if (valuta == "EUR") "€" else valuta}"
                } catch (ex: Exception) {
                    "❌ Collegamento non riuscito: ${ex.message?.take(140)}" + if (salva) "\nLe chiavi NON sono state salvate: controllale e riprova." else ""
                }
                collego = false
            }
        }
        Button({ if (api.isNotBlank() && email.isNotBlank() && pw.isNotBlank()) prova(api, email, pw, true)
                 else collegamento = "Compila tutti e tre i campi." }, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp),
               enabled = !collego, colors = ButtonDefaults.buttonColors(containerColor = c.acc)) {
            Text(if (collego) "Mi collego…" else "Salva e collega", color = c.bg)
        }
        if (salvate != null && api.isBlank()) Text("Prova il collegamento con le chiavi salvate", style = Testo.piccolo, color = c.acc,
            modifier = Modifier.clickable(enabled = !collego) { Chiavi.leggi(ctx)?.let { (a, e, p) -> prova(a, e, p, false) } }.padding(4.dp))
        if (collegamento.isNotEmpty()) Text(collegamento, style = Testo.corpo, color = if (collegamento.startsWith("✅")) c.su else c.testo2)
        TitoloSezione("IA del telefono (domande complesse)")
        val pronta = IALocale.pronta(ctx)
        Messaggio("Un piccolo modello di intelligenza artificiale **open source che gira dentro il telefono**: niente abbonamenti né chiavi. " +
                  "Prima di rispondere cerca online (notizie, Wikipedia) e usa i dati veri del bot. Si scarica **una volta sola**, circa **1,6 GB** (o 0,5 GB la leggera), ora scaricata a pezzi in parallelo: " +
                  "meglio col Wi-Fi. È più semplice di un'IA da computer: per domande difficili può sbagliare, quindi controlla sempre." +
                  (if (pronta) "\n✅ Installata: **${IALocale.nome(ctx) ?: "modello"}**." else ""))
        val dl = IALocale.download
        val vista = LocalView.current
        DisposableEffect(dl.attivo) { vista.keepScreenOn = dl.attivo; onDispose { vista.keepScreenOn = false } }
        if (dl.attivo) {
            LinearProgressIndicator(progress = { dl.progresso }, modifier = Modifier.fillMaxWidth().height(6.dp), color = c.acc)
            Text(dl.dettaglio, style = Testo.piccolo, color = c.muto)
            Text("Puoi cambiare scheda: il download continua. Tieni l'app aperta e il Wi-Fi acceso.", style = Testo.piccolo, color = c.muto)
        } else {
            Button({ IALocale.avviaDownload(ctx, leggera = false) }, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp),
                   colors = ButtonDefaults.buttonColors(containerColor = c.acc2)) {
                Text(if (pronta) "Riscarica l'IA completa (~1,6 GB)" else "Scarica l'IA completa (~1,6 GB)", color = c.bg)
            }
            Text("Oppure la versione leggera (~0,5 GB): si scarica in un terzo del tempo, ma ragiona peggio.", style = Testo.piccolo, color = c.acc,
                 modifier = Modifier.clickable { IALocale.avviaDownload(ctx, leggera = true) }.padding(4.dp))
        }
        if (dl.esito.isNotEmpty()) Text(dl.esito, style = Testo.corpo, color = c.acc)
        TitoloSezione("Bot su Telegram")
        Messaggio("**/stato** · **/resoconto** · **/stop** (non apre nuove operazioni) · **/riprendi**")
        Text("Tutor Trading 3.10 · app nativa · scopo didattico, non è consulenza finanziaria", style = Testo.piccolo, color = c.muto,
             modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
    }
}
