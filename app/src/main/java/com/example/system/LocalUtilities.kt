package com.example.system

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import java.security.SecureRandom
import java.util.Locale

/**
 * Utilitare locale reale (100% offline, instant):
 * baterie, memorie, stocare, rețea, conversii de unități, parole sigure, zar, monedă, numere aleatorii.
 */
object LocalUtilities {

    private val secureRandom = SecureRandom()

    fun readPhoneStatusReport(context: Context): String {
        // Baterie
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = if (tempTenths > 0) String.format(Locale.US, "%.1f°C", tempTenths / 10f) else "n/a"

        // Stocare
        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)

        // RAM
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val availRamGb = memInfo.availMem / (1024.0 * 1024.0 * 1024.0)
        val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)

        // Rețea
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val networkText = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi activ"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Date mobile active"
            else -> "Conectat"
        }

        val batteryLine = if (pct >= 0) {
            "• Baterie: $pct% (${if (charging) "se încarcă" else "pe baterie"}, $tempC)"
        } else "• Baterie: indisponibil"

        return buildString {
            appendLine("Stare telefon live:")
            appendLine(batteryLine)
            appendLine(String.format(Locale.US, "• Stocare liberă: %.1f GB din %.1f GB", freeGb, totalGb))
            appendLine(String.format(Locale.US, "• RAM disponibil: %.1f GB din %.1f GB", availRamGb, totalRamGb))
            append("• Rețea: $networkText")
        }
    }

    fun generateSecurePassword(length: Int = 16): String {
        val safeLen = length.coerceIn(8, 32)
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%&*-_"
        return buildString {
            repeat(safeLen) {
                append(chars[secureRandom.nextInt(chars.length)])
            }
        }
    }

    fun flipCoin(): String =
        if (secureRandom.nextBoolean()) "A picat: Cap! 🪙" else "A picat: Pajură! 🪙"

    fun rollDice(sides: Int = 6): String {
        val s = sides.coerceIn(2, 100)
        val value = secureRandom.nextInt(s) + 1
        return "Zarul cu $s fețe a arătat: $value 🎲"
    }

    fun randomNumber(min: Int, max: Int): String {
        val low = minOf(min, max)
        val high = maxOf(min, max)
        val diff = (high - low).coerceAtLeast(0)
        val value = if (diff == 0) low else low + secureRandom.nextInt(diff + 1)
        return "Număr aleatoriu între $low și $high: $value."
    }

    fun tryConvertUnits(rawInput: String): String? {
        val norm = RomanianTextUtils.normalizeForSearch(rawInput)
        val regex = Regex("([0-9]+(?:[.,][0-9]+)?)\\s*(km|kilometri|mile|mi|kg|kilograme|lb|lbs|livre|m|metri|ft|picioare|cm|centimetri|inch|in|c|grade\\s*c|celsius|f|grade\\s*f|fahrenheit|l|litri|gal|galoane)\\s+(?:in|to|cat\\s+e\\s+in|sunt)\\s*(km|kilometri|mile|mi|kg|kilograme|lb|lbs|livre|m|metri|ft|picioare|cm|centimetri|inch|in|c|grade\\s*c|celsius|f|grade\\s*f|fahrenheit|l|litri|gal|galoane)")
        val m = regex.find(norm) ?: return null
        val value = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val from = canonicalUnit(m.groupValues[2]) ?: return null
        val to = canonicalUnit(m.groupValues[3]) ?: return null
        if (from == to) return "$value $from = $value $to."

        val converted = when (from to to) {
            "km" to "mi" -> value * 0.621371
            "mi" to "km" -> value / 0.621371
            "kg" to "lb" -> value * 2.20462
            "lb" to "kg" -> value / 2.20462
            "m" to "ft" -> value * 3.28084
            "ft" to "m" -> value / 3.28084
            "cm" to "in" -> value / 2.54
            "in" to "cm" -> value * 2.54
            "l" to "gal" -> value * 0.264172
            "gal" to "l" -> value / 0.264172
            "°C" to "°F" -> value * 9.0 / 5.0 + 32.0
            "°F" to "°C" -> (value - 32.0) * 5.0 / 9.0
            else -> return null
        }
        return String.format(Locale.US, "%.2f %s = %.2f %s.", value, from, converted, to)
    }

    private fun canonicalUnit(u: String): String? = when {
        u == "km" || u.startsWith("kilometr") -> "km"
        u == "mi" || u.startsWith("mil") -> "mi"
        u == "kg" || u.startsWith("kilogram") -> "kg"
        u.startsWith("lb") || u.startsWith("livr") -> "lb"
        u == "m" || u.startsWith("metr") -> "m"
        u == "ft" || u.startsWith("picioar") -> "ft"
        u == "cm" || u.startsWith("centimetr") -> "cm"
        u == "in" || u.startsWith("inch") -> "in"
        u == "l" || u.startsWith("litr") -> "l"
        u.startsWith("gal") -> "gal"
        u == "c" || u.contains("celsius") || u.contains("grade c") -> "°C"
        u == "f" || u.contains("fahrenheit") || u.contains("grade f") -> "°F"
        else -> null
    }
}
