package br.com.contador_presencial.domain.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Utilitários de data compatíveis com API 24+ (sem dependência de java.time/desugaring).
 */
object DateFormatters {
    private const val ISO_DATE_PATTERN = "yyyy-MM-dd"
    private const val DISPLAY_DATE_PATTERN = "dd/MM/yyyy"

    fun currentIsoDate(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val formatter =
            SimpleDateFormat(ISO_DATE_PATTERN, Locale.US).apply {
                this.timeZone = timeZone
                isLenient = false
            }
        return formatter.format(Date(nowMillis))
    }

    fun formatIsoDateForDisplay(isoDate: String): String {
        val parser =
            SimpleDateFormat(ISO_DATE_PATTERN, Locale.US).apply {
                isLenient = false
            }
        val formatter = SimpleDateFormat(DISPLAY_DATE_PATTERN, Locale.getDefault())
        return runCatching {
            val parsed = parser.parse(isoDate) ?: return isoDate
            formatter.format(parsed)
        }.getOrDefault(isoDate)
    }
}
