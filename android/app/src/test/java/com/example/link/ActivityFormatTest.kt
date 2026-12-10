package com.example.link

import com.example.link.data.contactsSummary
import com.example.link.data.relativeTime
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ActivityFormatTest {

    private fun at(month: Int, day: Int, hour: Int, minute: Int) =
        Calendar.getInstance(TimeZone.getTimeZone("America/Guatemala")).run {
            clear()
            set(2026, month, day, hour, minute)
            timeInMillis
        }

    private val now = at(Calendar.DECEMBER, 10, 0, 30)

    @Test
    fun `hoy y ayer cambian a medianoche de Guatemala`() {
        assertEquals("Hoy · 0:05", relativeTime(at(Calendar.DECEMBER, 10, 0, 5), now))
        assertEquals("Ayer · 23:59", relativeTime(at(Calendar.DECEMBER, 9, 23, 59), now))
    }

    @Test
    fun `resumen de contactos`() {
        assertEquals("Sin contactos", contactsSummary(emptyList(), 0))
        assertEquals("3 contactos", contactsSummary(emptyList(), 3))
        assertEquals("Ana", contactsSummary(listOf("Ana"), 1))
        assertEquals("Ana, Luis y 3 más", contactsSummary(listOf("Ana", "Luis", "Eva"), 5))
    }
}
