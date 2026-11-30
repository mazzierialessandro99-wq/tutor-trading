package it.tutortrading.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

val Forma = RoundedCornerShape(22.dp)

@Composable
fun Scheda(modifier: Modifier = Modifier, bordo: Color? = null, sfondo: Brush? = null, onClick: (() -> Unit)? = null,
           contenuto: @Composable ColumnScope.() -> Unit) {
    val c = C
    var m = modifier.fillMaxWidth().clip(Forma)
        .background(sfondo ?: Brush.verticalGradient(listOf(c.surf.copy(alpha = if (c.scuro) .85f else 1f), c.surf.copy(alpha = if (c.scuro) .6f else 1f))))
        .border(1.dp, bordo ?: c.bordo, Forma)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(16.dp), content = contenuto)
}

@Composable
fun TitoloSezione(testo: String, destra: String = "") {
    Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp, start = 2.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(testo.uppercase(), style = Testo.sezione, color = C.muto, modifier = Modifier.weight(1f))
        if (destra.isNotEmpty()) Text(destra, style = Testo.piccolo, color = C.muto)
    }
}

private val COLORI_LOGO = listOf(0xFF4C7DFF, 0xFF8B5CFF, 0xFF18B47B, 0xFFE8961C, 0xFFEC5B8D, 0xFF14A7BB, 0xFFF07A32, 0xFF6F9C2F)

@Composable
fun Logo(nome: String, pallino: Color? = null, dim: Dp = 42.dp) {
    val parole = nome.replace(Regex("[^A-Za-z0-9 ]"), " ").split(" ").filter { it.isNotBlank() }
    val iniz = parole.take(2).joinToString("") { it.take(1) }.uppercase().ifEmpty { "?" }
    val col = Color(COLORI_LOGO[abs(nome.hashCode()) % COLORI_LOGO.size])
    Box(Modifier.size(dim)) {
        Box(Modifier.size(dim).clip(CircleShape).background(col), contentAlignment = Alignment.Center) {
            Text(iniz.take(2), color = Color.White, fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = (dim.value * .32f).sp)
        }
        if (pallino != null) Box(Modifier.size(13.dp).align(Alignment.BottomEnd).clip(CircleShape).background(C.surf).padding(2.dp).clip(CircleShape).background(pallino))
    }
}

@Composable
fun Etichetta(testo: String, colore: Color) {
    Text(testo, color = colore, fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.sp,
         modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(colore.copy(alpha = .15f)).padding(horizontal = 6.dp, vertical = 2.dp))
}

@Composable
fun Chip(testo: String, attivo: Boolean = false, onClick: (() -> Unit)? = null) {
    val c = C
    var m = Modifier.clip(CircleShape).background(if (attivo) c.acc.copy(alpha = .16f) else c.surf2.copy(alpha = .7f))
        .border(1.dp, if (attivo) c.acc.copy(alpha = .7f) else c.bordo, CircleShape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Text(testo, style = Testo.piccolo.copy(fontWeight = FontWeight.SemiBold), color = if (attivo) c.acc else c.testo2,
         modifier = m.padding(horizontal = 12.dp, vertical = 7.dp))
}

@Composable
fun SceltaChip(opzioni: List<String>, scelta: String, onScelta: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opzioni.forEach { o -> Chip(o, o == scelta) { onScelta(o) } }
    }
}

/** Testo con **grassetto** e righe che iniziano con "- " trasformate in elenchi puntati. */
fun ricco(testo: String, colGrassetto: Color): AnnotatedString = buildAnnotatedString {
    val righe = testo.trim().lines()
    righe.forEachIndexed { k, r0 ->
        val r = if (r0.trimStart().startsWith("- ")) "•  " + r0.trimStart().removePrefix("- ") else r0
        var i = 0
        Regex("\\*\\*(.+?)\\*\\*").findAll(r).forEach { m ->
            append(r.substring(i, m.range.first))
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colGrassetto)) { append(m.groupValues[1]) }
            i = m.range.last + 1
        }
        append(r.substring(i))
        if (k < righe.size - 1) append("\n")
    }
}

@Composable
fun TestoRicco(testo: String, modifier: Modifier = Modifier, colore: Color = C.testo2) {
    Text(ricco(testo, C.testo), style = Testo.corpo, color = colore, modifier = modifier)
}

@Composable
fun Sparkline(valori: List<Double>, modifier: Modifier = Modifier) {
    val c = C
    if (valori.size < 2) return
    val col = if (valori.last() >= valori.first()) c.su else c.giu
    Canvas(modifier) {
        val lo = valori.min(); val hi = valori.max(); val r = (hi - lo).takeIf { it > 0 } ?: 1.0
        val p = Path()
        valori.forEachIndexed { i, v ->
            val x = i * size.width / (valori.size - 1); val y = (size.height - ((v - lo) / r * size.height)).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, col, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

data class Linea(val y: Double, val colore: Color, val etichetta: String)

/** Grafico a linea che "si disegna" da sinistra a destra, con area sfumata e linee orizzontali opzionali. */
@Composable
fun Grafico(valori: List<Double>, modifier: Modifier = Modifier, base: Double? = null, seconda: List<Double>? = null,
            linee: List<Linea> = emptyList(), colore: Color? = null, chiave: Any = valori.size) {
    val c = C
    if (valori.size < 2) return
    val col = colore ?: if (valori.last() >= (base ?: valori.first())) c.su else c.giu
    val avanzamento = remember(chiave) { Animatable(0f) }
    LaunchedEffect(chiave) { avanzamento.animateTo(1f, tween(1300, easing = FastOutSlowInEasing)) }
    val pulsa = rememberInfiniteTransition(label = "p").animateFloat(1f, 2.8f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "r")
    Canvas(modifier) {
        val tutti = valori + (seconda ?: emptyList()) + listOfNotNull(base) + linee.map { it.y }
        val lo0 = tutti.min(); val hi0 = tutti.max(); val pad = (hi0 - lo0).takeIf { it > 0 }?.times(.1) ?: 1.0
        val lo = lo0 - pad; val hi = hi0 + pad
        fun y(v: Double) = (size.height - (v - lo) / (hi - lo) * size.height).toFloat()
        fun x(i: Int, n: Int) = i * size.width / (n - 1)
        val p = Path(); val area = Path()
        valori.forEachIndexed { i, v -> if (i == 0) { p.moveTo(0f, y(v)); area.moveTo(0f, size.height); area.lineTo(0f, y(v)) } else { p.lineTo(x(i, valori.size), y(v)); area.lineTo(x(i, valori.size), y(v)) } }
        area.lineTo(size.width, size.height); area.close()
        val tratteggio = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 7.dp.toPx()))
        if (base != null) drawLine(c.muto.copy(alpha = .7f), Offset(0f, y(base)), Offset(size.width, y(base)), 1.dp.toPx(), pathEffect = tratteggio)
        linee.forEach { l -> drawLine(l.colore, Offset(0f, y(l.y)), Offset(size.width, y(l.y)), 1.3.dp.toPx(), pathEffect = tratteggio) }
        if (seconda != null && seconda.size >= 2) {
            val q = Path()
            seconda.forEachIndexed { i, v -> if (i == 0) q.moveTo(0f, y(v)) else q.lineTo(x(i, seconda.size), y(v)) }
            drawPath(q, c.acc.copy(alpha = .8f), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))))
        }
        clipRect(right = size.width * avanzamento.value) {
            drawPath(area, Brush.verticalGradient(listOf(col.copy(alpha = .32f), col.copy(alpha = 0f))))
            drawPath(p, col.copy(alpha = .35f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(p, col, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        if (avanzamento.value >= .99f) {
            val fine = Offset(size.width, y(valori.last()))
            drawCircle(col.copy(alpha = (2.8f - pulsa.value) / 4f), 4.dp.toPx() * pulsa.value, fine)
            drawCircle(col, 4.dp.toPx(), fine)
        }
    }
}

/** Barra dallo stop loss (rosso) al take profit (verde): la lineetta è l'ingresso, il pallino il prezzo di adesso. */
@Composable
fun BarraLivelli(stop: Double?, tp: Double?, ingresso: Double, ora: Double) {
    val c = C
    if (stop == null || tp == null || tp <= stop) return
    fun pos(v: Double) = ((v - stop) / (tp - stop)).coerceIn(0.0, 1.0).toFloat()
    val anim = remember { Animatable(pos(ingresso)) }
    LaunchedEffect(ora) { anim.animateTo(pos(ora), tween(1100, easing = FastOutSlowInEasing)) }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Canvas(Modifier.fillMaxWidth().height(18.dp)) {
            val h = 8.dp.toPx(); val cy = size.height / 2
            drawRoundRect(Brush.horizontalGradient(listOf(c.giu, c.giu.copy(alpha = .35f), c.su.copy(alpha = .35f), c.su)),
                          Offset(0f, cy - h / 2), Size(size.width, h), CornerRadius(h, h))
            val xi = size.width * pos(ingresso)
            drawLine(c.testo2, Offset(xi, 0f), Offset(xi, size.height), 2.dp.toPx())
            val xo = size.width * anim.value
            drawCircle(c.acc.copy(alpha = .25f), 10.dp.toPx(), Offset(xo, cy))
            drawCircle(c.testo, 6.dp.toPx(), Offset(xo, cy))
            drawCircle(c.acc, 6.dp.toPx(), Offset(xo, cy), style = Stroke(2.5.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text("stop ${prezzo(stop)}", style = Testo.piccolo, color = c.giu)
            Spacer(Modifier.weight(1f))
            Text("ingresso ${prezzo(ingresso)}", style = Testo.piccolo, color = c.muto)
            Spacer(Modifier.weight(1f))
            Text("🎯 ${prezzo(tp)}", style = Testo.piccolo, color = c.su)
        }
    }
}

/** Il robot del bot (disegno originale): testa liscia, visiera scura, occhi che si illuminano e sbattono. */
@Composable
fun Robot(dim: Dp, occhi: Color = Color(0xFF5AD1FF)) {
    val t = rememberInfiniteTransition(label = "robot")
    val batti by t.animateFloat(1f, 1f, infiniteRepeatable(keyframes { durationMillis = 5000; 1f at 4600; .1f at 4750; 1f at 4900 }), label = "b")
    val galleggia by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1700), RepeatMode.Reverse), label = "g")
    val luce by t.animateFloat(.35f, .9f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "l")
    Canvas(Modifier.size(dim).offset(y = (-2 * galleggia).dp)) {
        val u = size.width / 100f
        drawRoundRect(Color(0xFFA5AEBE), Offset(39 * u, 82 * u), Size(22 * u, 12 * u), CornerRadius(5 * u))
        val testa = Path().apply {
            moveTo(50 * u, 7 * u); cubicTo(77 * u, 7 * u, 87 * u, 26 * u, 87 * u, 46 * u); cubicTo(87 * u, 70 * u, 70 * u, 86 * u, 50 * u, 86 * u)
            cubicTo(30 * u, 86 * u, 13 * u, 70 * u, 13 * u, 46 * u); cubicTo(13 * u, 26 * u, 23 * u, 7 * u, 50 * u, 7 * u); close()
        }
        drawPath(testa, Brush.linearGradient(listOf(Color.White, Color(0xFFC3CAD7)), Offset(13 * u, 7 * u), Offset(87 * u, 86 * u)))
        drawPath(testa, Color(0xFF97A1B2), style = Stroke(1.5f * u))
        drawRoundRect(Brush.radialGradient(listOf(Color(0xFF22304A), Color(0xFF06080D)), Offset(50 * u, 38 * u), 40 * u),
                      Offset(23 * u, 24 * u), Size(54 * u, 40 * u), CornerRadius(16 * u))
        for (cx in listOf(38f, 62f)) {
            drawOval(occhi.copy(alpha = luce * .35f), Offset((cx - 11) * u, 37 * u), Size(22 * u, 16 * u))
            scale(1f, batti, Offset(cx * u, 45 * u)) {
                drawOval(occhi, Offset((cx - 6) * u, 40.5f * u), Size(12 * u, 9 * u))
                drawCircle(Color.White, 1.4f * u, Offset((cx - 2) * u, 43.5f * u))
            }
        }
        val bocca = Path().apply { moveTo(41 * u, 74 * u); quadraticBezierTo(50 * u, 78 * u, 59 * u, 74 * u) }
        drawPath(bocca, Color(0xFF8A94A6), style = Stroke(2.4f * u, cap = StrokeCap.Round))
        drawCircle(Color(0xFFD6DCE6), 4 * u, Offset(15 * u, 48 * u)); drawCircle(Color(0xFFD6DCE6), 4 * u, Offset(85 * u, 48 * u))
    }
}

@Composable
fun Riga(sinistra: @Composable () -> Unit, centro: @Composable ColumnScope.() -> Unit, destra: @Composable ColumnScope.() -> Unit,
         onClick: (() -> Unit)? = null) {
    var m = Modifier.fillMaxWidth()
    if (onClick != null) m = m.clickable(onClick = onClick)
    Row(m.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        sinistra()
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), content = centro)
        Column(horizontalAlignment = Alignment.End, content = destra)
    }
}

@Composable
fun Voce(testo: String, sotto: String? = null) {
    Text(testo, style = Testo.voce, color = C.testo, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (sotto != null) Text(sotto, style = Testo.piccolo, color = C.muto, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
fun Pallino(colore: Color, dim: Dp = 8.dp) {
    val l by rememberInfiniteTransition(label = "pl").animateFloat(.4f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(dim).clip(CircleShape).background(colore.copy(alpha = l)))
}

@Composable
fun Messaggio(testo: String) {
    Scheda { TestoRicco(testo) }
}

@Composable
fun Distanza(h: Dp = 10.dp) = Spacer(Modifier.height(h))

@Composable
fun Larghezza(w: Dp = 8.dp) = Spacer(Modifier.width(w))
