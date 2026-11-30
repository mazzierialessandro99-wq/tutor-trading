package it.tutortrading.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TemaTutor { AppTutor() } }
    }
}

/** Tutto lo stato dell'app: memoria del bot, prezzi dei mercati, schermate aperte. */
class Stato : ViewModel() {
    var memoria by mutableStateOf<Memoria?>(null)
    var ricerca by mutableStateOf<Ricerca?>(null)
    var piano by mutableStateOf<Piano?>(null)
    var erroreMemoria by mutableStateOf<String?>(null)
    val serie = mutableStateMapOf<String, Serie>()
    var eurusd by mutableDoubleStateOf(1.08)
    var caricando by mutableStateOf(false)
    var mercatiFalliti by mutableStateOf(0)
    var mercatoAperto by mutableStateOf<Mercato?>(null)
    var lezioneAperta by mutableStateOf<Lezione?>(null)
    var pagina by mutableStateOf(0)
    var richiestaPagina by mutableStateOf<Int?>(null)

    fun apriMercato(m: Mercato) { mercatoAperto = m; richiestaPagina = 1 }

    init {
        viewModelScope.launch { while (true) { aggiornaMemoria(); delay(60_000) } }
        caricaMercati()
    }

    var aggiornando by mutableStateOf(false)
    var aggiornatoAlle by mutableStateOf<java.time.LocalTime?>(null)

    /** Scorrimento verso il basso: rilegge subito memoria del bot, ricerca, piano e prezzi. */
    fun aggiornaTutto() {
        if (aggiornando) return
        aggiornando = true
        viewModelScope.launch {
            ricerca = null; piano = null
            aggiornaMemoria(forza = true)
            caricaMercati()
            delay(400)
            aggiornando = false
        }
    }

    suspend fun aggiornaMemoria(forza: Boolean = false) {
        try {
            val t = if (forza) System.currentTimeMillis() else System.currentTimeMillis() / 30_000
            memoria = leggiMemoria(scarica("$REPO_RAW/dati/stato_sentinella.json?t=$t"))
            erroreMemoria = null
            aggiornatoAlle = java.time.LocalTime.now(ROMA)
            if (ricerca == null) ricerca = runCatching { leggiRicerca(scarica("$REPO_RAW/dati/ricerca_esito.json")) }.getOrNull()
            if (piano == null) piano = runCatching { leggiPiano(scarica("$REPO_RAW/main/piano.json")) }.getOrNull()
        } catch (e: Exception) {
            erroreMemoria = "Non riesco a leggere la memoria del bot (${e.message?.take(60)})."
        }
    }

    fun caricaMercati() {
        if (caricando) return
        caricando = true
        viewModelScope.launch {
            val limite = Semaphore(6)
            runCatching { eurusd = Serie(candele("EURUSD=X", "1mo")).ultimo }
            var falliti = 0
            MERCATI.map { m ->
                async {
                    limite.withPermit {
                        try { serie[m.ticker] = Serie(candele(m.ticker)) } catch (e: Exception) { falliti++ }
                    }
                }
            }.awaitAll()
            mercatiFalliti = falliti
            caricando = false
        }
    }

    suspend fun serieDi(ticker: String): Serie? {
        serie[ticker]?.let { return it }
        return try { Serie(candele(ticker)).also { serie[ticker] = it } } catch (e: Exception) { null }
    }

    fun cambio(valuta: String) = if (valuta == "EUR") 1.0 else eurusd
}

val PAGINE = listOf("Home", "Mercati", "Bot", "Impara", "Altro")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTutor(s: Stato = viewModel()) {
    val c = C
    val pager = rememberPagerState(pageCount = { PAGINE.size })
    val scope = rememberCoroutineScope()
    val ctxApp = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { Aggiorna.controlla(ctxApp) }
    LaunchedEffect(pager.currentPage) { s.pagina = pager.currentPage }
    LaunchedEffect(s.richiestaPagina) { s.richiestaPagina?.let { pager.animateScrollToPage(it); s.richiestaPagina = null } }
    BackHandler(enabled = s.mercatoAperto != null || s.lezioneAperta != null || pager.currentPage != 0) {
        when {
            s.lezioneAperta != null -> s.lezioneAperta = null
            s.mercatoAperto != null -> s.mercatoAperto = null
            else -> scope.launch { pager.animateScrollToPage(0) }
        }
    }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        // luce morbida in alto
        Box(Modifier.fillMaxWidth().height(320.dp).background(Brush.verticalGradient(listOf(c.acc2.copy(alpha = if (c.scuro) .16f else .08f), c.bg))))
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // niente barra: solo i puntini (quello della scheda attiva è allungato e luminoso)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically) {
                PAGINE.forEachIndexed { i, _ ->
                    val attivo = pager.currentPage == i
                    val w by animateDpAsState(if (attivo) 24.dp else 6.dp, label = "w")
                    Box(Modifier.padding(horizontal = 3.dp).height(6.dp).width(w).clip(CircleShape)
                        .background(if (attivo) Brush.horizontalGradient(listOf(c.acc, c.acc2)) else Brush.horizontalGradient(listOf(c.muto.copy(alpha = .4f), c.muto.copy(alpha = .4f))))
                        .clickable { scope.launch { pager.animateScrollToPage(i) } })
                }
            }
            BannerAggiornamento()
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 2) { p ->
                when (p) {
                    0 -> Aggiornabile(s) { PaginaHome(s) }
                    1 -> Aggiornabile(s) { PaginaMercati(s) }
                    2 -> PaginaBot(s)
                    3 -> PaginaImpara(s)
                    else -> PaginaAltro(s)
                }
            }
        }
    }
}

/** Tira giù per aggiornare, come nelle app vere: dati del bot, prezzi e controllo di nuove versioni. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun Aggiornabile(s: Stato, contenuto: @Composable () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val stato = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = s.aggiornando,
        onRefresh = { s.aggiornaTutto(); Aggiorna.controlla(ctx) },
        state = stato,
        modifier = Modifier.fillMaxSize(),
        indicator = {
            androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator(
                state = stato, isRefreshing = s.aggiornando, modifier = Modifier.align(Alignment.TopCenter),
                containerColor = C.surf, color = C.acc)
        }
    ) { contenuto() }
}
