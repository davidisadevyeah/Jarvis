package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import java.util.Calendar

enum class HolidayMode(val id: String, val labelRo: String) {
    AUTO("AUTO", "Automat"),
    CHRISTMAS("CHRISTMAS", "Crăciun"),
    NEW_YEAR("NEW_YEAR", "Revelion"),
    WINTER("WINTER", "Iarnă"),
    OFF("OFF", "Normal");

    companion object {
        fun fromId(id: String): HolidayMode =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class ActiveHoliday {
    NONE,
    WINTER_COUNTDOWN,
    CHRISTMAS,
    NEW_YEAR,
    OLD_CHRISTMAS
}

@Immutable
data class SeasonalHolidayInfo(
    val holiday: ActiveHoliday,
    val badgeText: String,
    val updateTitle: String,
    val updateSubtitle: String,
    val greetingRo: String,
    val daysToChristmas: Int?,
    val primaryOverride: Color? = null,
    val secondaryOverride: Color? = null,
    val glowOverride: Color? = null,
    val backdropTopOverride: Color? = null,
    val backdropBottomOverride: Color? = null,
    val hasSnow: Boolean = false,
    val hasGoldSparkles: Boolean = false,
    val isForcedPreview: Boolean = false
) {
    val isActive: Boolean get() = holiday != ActiveHoliday.NONE
}

object SeasonalHolidayManager {

    private fun daysUntilChristmas(calendar: Calendar): Int? {
        val month = calendar.get(Calendar.MONTH) // 0-indexed: 11 = Decembrie
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        return when {
            month == Calendar.DECEMBER && day < 25 -> 25 - day
            month == Calendar.DECEMBER && day == 25 -> 0
            else -> null
        }
    }

    fun resolve(mode: HolidayMode, nowMillis: Long = System.currentTimeMillis()): SeasonalHolidayInfo {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val month = cal.get(Calendar.MONTH)
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val daysToXmas = daysUntilChristmas(cal)

        return when (mode) {
            HolidayMode.OFF -> noneInfo(daysToXmas)
            HolidayMode.CHRISTMAS -> christmasInfo(daysToXmas, forced = true)
            HolidayMode.NEW_YEAR -> newYearInfo(forced = true)
            HolidayMode.WINTER -> winterInfo(daysToXmas, forced = true)
            HolidayMode.AUTO -> when {
                // 24–26 Decembrie: Update de Crăciun
                month == Calendar.DECEMBER && day in 24..26 ->
                    christmasInfo(daysToXmas = 0, forced = false)

                // 31 Decembrie – 2 Ianuarie: Update de Revelion / Anul Nou
                (month == Calendar.DECEMBER && day == 31) || (month == Calendar.JANUARY && day in 1..2) ->
                    newYearInfo(forced = false)

                // 6–7 Ianuarie: Boboteaza / Crăciunul pe rit vechi
                month == Calendar.JANUARY && day in 6..7 ->
                    oldChristmasInfo()

                // 1–23 Decembrie & 27–30 Decembrie: Sezon Sărbători de Iarnă (cu numărătoare inversă)
                month == Calendar.DECEMBER ->
                    winterInfo(daysToXmas, forced = false)

                // Restul lunii Ianuarie: Iarnă
                month == Calendar.JANUARY ->
                    winterInfo(daysToXmas = null, forced = false)

                else -> noneInfo(daysToXmas)
            }
        }
    }

    private fun christmasInfo(daysToXmas: Int?, forced: Boolean) = SeasonalHolidayInfo(
        holiday = ActiveHoliday.CHRISTMAS,
        badgeText = "🎄 Crăciun",
        updateTitle = "Update de Crăciun activ!",
        updateSubtitle = "Crăciun fericit! Interfața JARVIS are temă festivă roșu-auriu, brad de noapte smarald, fulgi de zăpadă și sclipiri calde.",
        greetingRo = "Crăciun fericit!",
        daysToChristmas = daysToXmas,
        primaryOverride = Color(0xFFFF4D5A),
        secondaryOverride = Color(0xFFFFD166),
        glowOverride = Color(0x55FF4D5A),
        backdropTopOverride = Color(0xFF0E291D),
        backdropBottomOverride = Color(0xFF07110C),
        hasSnow = true,
        hasGoldSparkles = true,
        isForcedPreview = forced
    )

    private fun newYearInfo(forced: Boolean) = SeasonalHolidayInfo(
        holiday = ActiveHoliday.NEW_YEAR,
        badgeText = "🎆 Anul Nou",
        updateTitle = "Update de Revelion activ!",
        updateSubtitle = "La mulți ani! Temă nocturnă cu auriu șampanie, sclipiri festive și zăpadă cristalină.",
        greetingRo = "La mulți ani!",
        daysToChristmas = null,
        primaryOverride = Color(0xFFFFD54F),
        secondaryOverride = Color(0xFF64B5F6),
        glowOverride = Color(0x55FFD54F),
        backdropTopOverride = Color(0xFF101936),
        backdropBottomOverride = Color(0xFF040712),
        hasSnow = true,
        hasGoldSparkles = true,
        isForcedPreview = forced
    )

    private fun oldChristmasInfo() = SeasonalHolidayInfo(
        holiday = ActiveHoliday.OLD_CHRISTMAS,
        badgeText = "✨ Sărbători",
        updateTitle = "Update de Sărbători activ!",
        updateSubtitle = "Crăciun fericit și Sărbători luminate! Temă alb-argintiu cu accente aurii și ninsoare lină.",
        greetingRo = "Sărbători fericite!",
        daysToChristmas = null,
        primaryOverride = Color(0xFF90CAF9),
        secondaryOverride = Color(0xFFFFD166),
        glowOverride = Color(0x5590CAF9),
        backdropTopOverride = Color(0xFF0B1F3A),
        backdropBottomOverride = Color(0xFF040914),
        hasSnow = true,
        hasGoldSparkles = true,
        isForcedPreview = false
    )

    private fun winterInfo(daysToXmas: Int?, forced: Boolean): SeasonalHolidayInfo {
        val countdownLabel = when (daysToXmas) {
            null -> "Iarnă"
            0 -> "Crăciun!"
            1 -> "1 zi până la Crăciun"
            else -> "$daysToXmas zile până la Crăciun"
        }
        val subtitle = when (daysToXmas) {
            null -> "Sezonul de iarnă este activ cu ninsoare delicată și reflexii de gheață."
            0 -> "Astăzi e Crăciunul! Poți activa instant tema festivă de Crăciun."
            1 -> "Mai este 1 zi până la Crăciun! Update-ul festiv pornește automat pe 24 Decembrie."
            else -> "Mai sunt $daysToXmas zile până la Crăciun! Update-ul de Crăciun pornește automat pe 24 Decembrie."
        }
        return SeasonalHolidayInfo(
            holiday = ActiveHoliday.WINTER_COUNTDOWN,
            badgeText = "❄️ $countdownLabel",
            updateTitle = "Update Sărbători de Iarnă",
            updateSubtitle = subtitle,
            greetingRo = "Sărbători frumoase!",
            daysToChristmas = daysToXmas,
            primaryOverride = Color(0xFF6CE5FF),
            secondaryOverride = Color(0xFFFFD166),
            glowOverride = Color(0x556CE5FF),
            backdropTopOverride = Color(0xFF071B33),
            backdropBottomOverride = Color(0xFF030916),
            hasSnow = true,
            hasGoldSparkles = daysToXmas != null,
            isForcedPreview = forced
        )
    }

    private fun noneInfo(daysToXmas: Int?) = SeasonalHolidayInfo(
        holiday = ActiveHoliday.NONE,
        badgeText = "",
        updateTitle = "",
        updateSubtitle = "",
        greetingRo = "",
        daysToChristmas = daysToXmas,
        hasSnow = false,
        hasGoldSparkles = false
    )
}
