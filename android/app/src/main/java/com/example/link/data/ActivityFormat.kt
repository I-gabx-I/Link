package com.example.link.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

// Misma zona con la que el servidor cuenta "hoy"
private val GUATEMALA: TimeZone = TimeZone.getTimeZone("America/Guatemala")

fun relativeTime(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    val locale = Locale("es", "GT")
    fun dayOf(millis: Long, daysBack: Int = 0) = Calendar.getInstance(GUATEMALA).run {
        timeInMillis = millis
        add(Calendar.DAY_OF_YEAR, -daysBack)
        get(Calendar.YEAR) * 1000 + get(Calendar.DAY_OF_YEAR)
    }
    fun format(pattern: String) = SimpleDateFormat(pattern, locale).run {
        timeZone = GUATEMALA
        format(timestamp)
    }
    val day = when (dayOf(timestamp)) {
        dayOf(now) -> "Hoy"
        dayOf(now, daysBack = 1) -> "Ayer"
        else -> format("d MMM")
    }
    return "$day · ${format("H:mm")}"
}

// "María, Luis y 3 más"
fun summarize(names: List<String>, total: Int, shown: Int): String {
    val visible = names.take(shown)
    val rest = total - visible.size
    val text = visible.joinToString(", ")
    return if (rest > 0) "$text y $rest más" else text
}

fun contactsSummary(important: List<String>, total: Int): String = when {
    total == 0 -> "Sin contactos"
    important.isNotEmpty() -> summarize(important, total, shown = 2)
    total == 1 -> "1 contacto"
    else -> "$total contactos"
}
