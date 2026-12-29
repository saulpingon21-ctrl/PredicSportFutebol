package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DateFormatUtil {
    fun formatMatchDate(timestampSeconds: Long, isoFallback: String = ""): String {
        if (timestampSeconds <= 0L) {
            return isoFallback.take(10).ifBlank { "Fecha por confirmar" }
        }
        val date = Date(timestampSeconds * 1000L)
        val sdf = SimpleDateFormat("dd MMM · HH:mm", Locale.forLanguageTag("es-ES"))
        sdf.timeZone = TimeZone.getDefault()
        return sdf.format(date)
    }

    fun formatShortDate(timestampSeconds: Long, isoFallback: String = ""): String {
        if (timestampSeconds <= 0L) {
            return isoFallback.take(10).ifBlank { "—" }
        }
        val date = Date(timestampSeconds * 1000L)
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("es-ES"))
        sdf.timeZone = TimeZone.getDefault()
        return sdf.format(date)
    }

    fun fmtDouble(value: Double?): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "—"
        return String.format(Locale.US, "%.2f", value)
    }

    fun fmtOdds(value: Double?): String = fmtDouble(value)
}
