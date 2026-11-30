package it.tutortrading.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Aggiornamenti come le app vere: all'avvio controlla la Release su GitHub e, se c'è una versione nuova, la installa sopra. */
object Aggiorna {
    private const val BASE = "https://github.com/mazzierialessandro99-wq/tutor-trading/releases/download/app-android/"
    class Nuova(val codice: Long, val nome: String, val note: String)
    var nuova by mutableStateOf<Nuova?>(null); private set
    var progresso by mutableStateOf(-1f); private set
    var errore by mutableStateOf(""); private set
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun versione(ctx: Context): Long {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
    }

    fun controlla(ctx: Context) {
        val app = ctx.applicationContext
        ambito.launch {
            try {
                val j = JSONObject(scarica(BASE + "versione.json?t=" + System.currentTimeMillis() / 600_000))
                val codice = j.optLong("versionCode")
                if (codice > versione(app)) nuova = Nuova(codice, j.optString("versionName"), j.optString("note"))
            } catch (_: Exception) { }
        }
    }

    fun installa(ctx: Context) {
        val app = ctx.applicationContext
        if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
            errore = "Consenti a Tutor Trading di installare app (si apre l'impostazione), poi torna qui e ripremi Aggiorna."
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")))
            return
        }
        if (progresso >= 0f) return
        progresso = 0f; errore = ""
        ambito.launch {
            try {
                val dir = File(app.cacheDir, "apk").apply { mkdirs() }
                val f = File(dir, "TutorTrading.apk")
                withContext(Dispatchers.IO) {
                    val c = URL(BASE + "TutorTrading.apk").openConnection() as HttpURLConnection
                    c.instanceFollowRedirects = true; c.connectTimeout = 20000; c.readTimeout = 60000
                    val tot = c.contentLengthLong.coerceAtLeast(1)
                    c.inputStream.use { inp -> f.outputStream().use { out ->
                        val buf = ByteArray(1 shl 16); var letti = 0L; var n: Int
                        while (inp.read(buf).also { n = it } > 0) { out.write(buf, 0, n); letti += n; progresso = (letti.toFloat() / tot).coerceAtMost(1f) }
                    } }
                    c.disconnect()
                }
                val uri = FileProvider.getUriForFile(app, "${app.packageName}.file", f)
                app.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                errore = "Download non riuscito: ${e.message?.take(100)}"
            } finally { progresso = -1f }
        }
    }
}

@Composable
fun BannerAggiornamento() {
    val c = C
    val ctx = LocalContext.current
    val n = Aggiorna.nuova
    AnimatedVisibility(n != null) {
        if (n != null) Scheda(bordo = c.acc.copy(alpha = .8f), sfondo = Brush.linearGradient(listOf(c.acc.copy(alpha = .16f), c.acc2.copy(alpha = .12f))),
                              modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Nuova versione ${n.nome}", style = Testo.voce, color = c.testo)
                    if (n.note.isNotBlank()) Text(n.note, style = Testo.piccolo, color = c.testo2)
                }
                Button({ Aggiorna.installa(ctx) }, shape = RoundedCornerShape(14.dp), enabled = Aggiorna.progresso < 0f,
                       colors = ButtonDefaults.buttonColors(containerColor = c.acc)) { Text("Aggiorna", color = c.bg) }
            }
            if (Aggiorna.progresso >= 0f) LinearProgressIndicator(progress = { Aggiorna.progresso }, color = c.acc,
                modifier = Modifier.fillMaxWidth().height(5.dp).padding(top = 8.dp))
            if (Aggiorna.errore.isNotEmpty()) Text(Aggiorna.errore, style = Testo.piccolo, color = c.testo2, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
