package it.tutortrading.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

val chatMessaggi = mutableStateListOf<Pair<Boolean, String>>()   // (è del bot?, testo)

@Composable
fun PaginaBot(s: Stato) {
    val c = C
    var vista by remember { mutableStateOf("Chat") }
    val st = statoBot(s.memoria, s.ricerca)
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).imePadding()) {
        Intestazione("", "Bot") { PillolaStato(st) }
        Scheda(sfondo = Brush.linearGradient(listOf(c.acc.copy(alpha = .14f), c.surf.copy(alpha = .8f), c.acc2.copy(alpha = .14f)))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(76.dp).clip(CircleShape).background(Brush.radialGradient(listOf(c.acc.copy(alpha = .35f), c.acc.copy(alpha = 0f)))),
                    contentAlignment = Alignment.Center) { Robot(62.dp) }
                Column(Modifier.padding(start = 12.dp)) {
                    Text("Sentinella", style = Testo.voce.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold), color = c.testo)
                    Text(st.frase, style = Testo.corpo, color = c.testo2)
                }
            }
        }
        Distanza(10.dp)
        SceltaChip(listOf("Chat", "Attività"), vista) { vista = it }
        Distanza(6.dp)
        if (vista == "Attività") Attivita(s) else ChatBot(s)
    }
}

@Composable
fun Attivita(s: Stato) {
    val c = C
    val d = s.memoria?.decisioni ?: emptyList()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (d.isEmpty()) item { Messaggio("Qui vedrai ogni decisione del bot: segnali visti, operazioni aperte o saltate, e il motivo.") }
        items(d.take(60)) { x ->
            Scheda {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(c.surf2), contentAlignment = Alignment.Center) { Text(x.icona, fontSize = 16.sp) }
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(x.mercato, style = Testo.voce.copy(fontSize = 14.sp), color = c.testo)
                        Text("${x.decisione} · ${x.motivo}", style = Testo.piccolo, color = c.muto)
                    }
                    x.ora?.let { Text("${it.dayOfMonth}/${it.monthValue}\n${"%02d".format(it.hour)}:${"%02d".format(it.minute)}", style = Testo.piccolo, color = c.muto) }
                }
            }
        }
        item { Text("✅ aperta · 🏁 chiusa · ❌ in perdita · ⏸️ segnale non aperto · 🔬 solo studiato · ⏳ tempo scaduto · 📅 ribilanciamento · 🌩️ tensione",
                    style = Testo.piccolo, color = c.muto) }
    }
}

@Composable
fun ChatBot(s: Stato) {
    val c = C
    if (chatMessaggi.isEmpty()) chatMessaggi.add(true to "Ciao! 👋 Sono Sentinella. Chiedimi pure qualcosa, oppure tocca un suggerimento qui sotto.")
    var testo by remember { mutableStateOf("") }
    val lista = rememberLazyListState()
    LaunchedEffect(chatMessaggi.size) { lista.animateScrollToItem(maxOf(0, chatMessaggi.size - 1)) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pensa by remember { mutableStateOf(false) }
    var pensiero by remember { mutableStateOf("") }
    fun chiedi(q: String) {
        if (q.isBlank() || pensa) return
        chatMessaggi.add(false to q)
        val rapida = rispondi(q, s)
        // comandi brevi e suggerimenti: risposta immediata con le regole. Domande vere: l'IA del telefono + ricerche online
        // domande sui dati (operazioni, conto, semafori): risposta immediata. L'IA solo se serve ragionare o la regola non ha capito
        // se le regole hanno una risposta (anche ai "perché" sul bot) vale quella: è sui dati veri. L'IA solo per ciò che non sanno
        // le domande vere ("perché…", "come mai…") le legge l'IA, con in mano la risposta dei dati; i comandi brevi e i suggerimenti no
        val complessa = rapida.startsWith("Non sono sicuro") || (q !in SUGGERIMENTI && chiedeRagionamento(q))
        if (!complessa || !IALocale.pronta(ctx)) { chatMessaggi.add(true to rapida); return }
        pensa = true; pensiero = if (serveOnline(q)) "Cerco online e ragiono…" else "Ragiono sui dati del bot…"
        scope.launch {
            val r = try { IALocale.rispondi(ctx, q, s, rapida.takeUnless { it.startsWith("Non sono sicuro") }) } catch (e: Exception) { "Non riesco a ragionarci adesso (${e.message?.take(80)}). Risposta rapida:\n$rapida" }
            chatMessaggi.add(true to r); pensa = false
        }
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), state = lista, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
            items(chatMessaggi) { (bot, t) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (bot) Arrangement.Start else Arrangement.End, verticalAlignment = Alignment.Bottom) {
                    if (bot) { Robot(26.dp); Larghezza(6.dp) }
                    val forma = RoundedCornerShape(20.dp, 20.dp, if (bot) 20.dp else 6.dp, if (bot) 6.dp else 20.dp)
                    Box(Modifier.widthIn(max = 290.dp).clip(forma)
                        .background(if (bot) Brush.linearGradient(listOf(c.surf, c.surf2)) else Brush.linearGradient(listOf(c.acc, c.acc2)))
                        .padding(horizontal = 14.dp, vertical = 10.dp)) {
                        if (bot) TestoRicco(t) else Text(t, style = Testo.corpo, color = c.bg)
                    }
                }
            }
        }
        if (pensa) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Robot(26.dp); Larghezza(8.dp); Text(pensiero, style = Testo.piccolo, color = c.muto)
        }
        if (!IALocale.pronta(LocalContext.current)) Text("Risposte rapide. Per le domande complesse scarica l'IA del telefono in Altro → Opzioni.",
            style = Testo.piccolo, color = c.muto, modifier = Modifier.padding(top = 6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            items(SUGGERIMENTI) { q -> Chip(q) { chiedi(q) } }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(testo, { testo = it }, Modifier.weight(1f), placeholder = { Text("Scrivi al bot…", style = Testo.corpo) },
                              shape = RoundedCornerShape(18.dp), textStyle = Testo.corpo.copy(color = c.testo), maxLines = 3)
            Larghezza(8.dp)
            Box(Modifier.size(48.dp).clip(CircleShape).background(Brush.linearGradient(listOf(c.acc, c.acc2)))
                .clickable { chiedi(testo); testo = "" }, contentAlignment = Alignment.Center) {
                Text("↑", color = c.bg, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
