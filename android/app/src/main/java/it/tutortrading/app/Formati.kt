package it.tutortrading.app

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

private val IT = Locale.ITALY

fun num(x: Double, dec: Int = 2): String {
    val f = NumberFormat.getNumberInstance(IT)
    f.minimumFractionDigits = dec
    f.maximumFractionDigits = dec
    return f.format(x)
}

fun prezzo(p: Double): String = num(p, if (abs(p) < 10) 4 else 2)

fun quote(q: Double): String = num(q, if (q >= 100) 0 else if (q >= 1) 2 else 4)

fun euro(x: Double, dec: Int = 2): String = (if (x >= 0) "+" else "−") + num(abs(x), dec) + " €"

fun pct(x: Double, dec: Int = 2): String = (if (x >= 0) "+" else "−") + num(abs(x), dec) + "%"
