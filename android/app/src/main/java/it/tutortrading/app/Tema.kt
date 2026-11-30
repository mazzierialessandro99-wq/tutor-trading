package it.tutortrading.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal), Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold), Font(R.font.inter_bold, FontWeight.Bold),
)
val Grotesk = FontFamily(Font(R.font.grotesk_semibold, FontWeight.SemiBold), Font(R.font.grotesk_bold, FontWeight.Bold))

data class Colori(
    val bg: Color, val surf: Color, val surf2: Color, val bordo: Color, val testo: Color, val testo2: Color, val muto: Color,
    val acc: Color, val acc2: Color, val su: Color, val giu: Color, val giallo: Color, val scuro: Boolean,
) {
    fun semaforo(c: Colore) = when (c) { Colore.VERDE -> su; Colore.GIALLO -> giallo; Colore.ROSSO -> giu }
    fun segno(x: Double) = if (x >= 0) su else giu
}

val SCURO = Colori(
    bg = Color(0xFF06070B), surf = Color(0xFF0E1017), surf2 = Color(0xFF171A24), bordo = Color(0x1FFFFFFF),
    testo = Color(0xFFF2F5FB), testo2 = Color(0xFFB9C0D0), muto = Color(0xFF7D8599), acc = Color(0xFF38D9FF),
    acc2 = Color(0xFF8B5CFF), su = Color(0xFF3DF2A5), giu = Color(0xFFFF4D6D), giallo = Color(0xFFF5B524), scuro = true,
)
val CHIARO = Colori(
    bg = Color(0xFFF4F6FB), surf = Color(0xFFFFFFFF), surf2 = Color(0xFFEEF1F7), bordo = Color(0x14000000),
    testo = Color(0xFF0B0E16), testo2 = Color(0xFF3E4556), muto = Color(0xFF6B7386), acc = Color(0xFF0AA5D6),
    acc2 = Color(0xFF6D3CFF), su = Color(0xFF0AA86F), giu = Color(0xFFE5384B), giallo = Color(0xFFD68A00), scuro = false,
)

val LocalColori = staticCompositionLocalOf { SCURO }
val C: Colori @Composable get() = LocalColori.current

object Testo {
    val numeroGrande = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 44.sp, letterSpacing = (-1.5).sp)
    val titolo = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 28.sp, letterSpacing = (-.5).sp)
    val sezione = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.6.sp)
    val voce = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    val corpo = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp)
    val piccolo = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp)
    val numero = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
}

@Composable
fun TemaTutor(contenuto: @Composable () -> Unit) {
    val c = if (isSystemInDarkTheme()) SCURO else CHIARO
    val schema = if (c.scuro) darkColorScheme(primary = c.acc, secondary = c.acc2, background = c.bg, surface = c.surf,
                                               onSurface = c.testo, onBackground = c.testo)
                 else lightColorScheme(primary = c.acc, secondary = c.acc2, background = c.bg, surface = c.surf,
                                       onSurface = c.testo, onBackground = c.testo)
    CompositionLocalProvider(LocalColori provides c) {
        MaterialTheme(colorScheme = schema, content = contenuto)
    }
}
