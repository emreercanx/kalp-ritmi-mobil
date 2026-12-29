/*
 * Kalp Ritmi — cihaz içi namaz vakitleri ve Hicri tarih hesapları.
 */
package org.isoron.uhabits.activities.kr

import java.util.Calendar
import java.util.Locale
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

data class KrPrayerSlot(val key: String, val label: String, val time: Calendar)

data class KrLocation(val name: String, val lat: Double, val lon: Double)

object KrLocations {
    val cities = listOf(
        KrLocation("Ankara", 39.9334, 32.8597),
        KrLocation("İstanbul", 41.0082, 28.9784),
        KrLocation("İzmir", 38.4237, 27.1428),
        KrLocation("Bursa", 40.1885, 29.0610),
        KrLocation("Antalya", 36.8969, 30.7133),
        KrLocation("Konya", 37.8746, 32.4932),
        KrLocation("Kayseri", 38.7348, 35.4672),
        KrLocation("Adana", 37.0000, 35.3213),
        KrLocation("Gaziantep", 37.0662, 37.3833),
        KrLocation("Diyarbakır", 37.9144, 40.2306),
        KrLocation("Erzurum", 39.9043, 41.2679),
        KrLocation("Trabzon", 41.0027, 39.7168),
        KrLocation("Samsun", 41.2867, 36.3300),
        KrLocation("Malatya", 38.3552, 38.3095),
        KrLocation("Van", 38.5012, 43.3729),
        KrLocation("Eskişehir", 39.7767, 30.5206)
    )
}

object KrPrayerCalc {
    private const val FAJR_ANGLE = 18.0
    private const val ISHA_ANGLE = 17.0

    private fun julianDate(y: Int, m: Int, d: Int): Double {
        var year = y
        var month = m
        if (month <= 2) {
            year -= 1
            month += 12
        }
        val a = floor(year / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (year + 4716)) + floor(30.6001 * (month + 1)) + d + b - 1524.5
    }

    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = Math.toRadians((357.529 + 0.98560028 * d) % 360.0)
        val q = (280.459 + 0.98564736 * d) % 360.0
        val l = Math.toRadians((q + 1.915 * sin(g) + 0.020 * sin(2 * g)) % 360.0)
        val e = Math.toRadians(23.439 - 0.00000036 * d)
        val decl = asin(sin(e) * sin(l))
        var ra = Math.toDegrees(kotlin.math.atan2(cos(e) * sin(l), cos(l))) / 15.0
        ra = ((ra % 24) + 24) % 24
        val eqt = q / 15.0 - ra
        return decl to eqt
    }

    private fun hourAngle(lat: Double, decl: Double, angle: Double): Double? {
        val latRad = Math.toRadians(lat)
        val cosH = (sin(Math.toRadians(-angle)) - sin(latRad) * sin(decl)) / (cos(latRad) * cos(decl))
        if (cosH < -1.0 || cosH > 1.0) return null
        return Math.toDegrees(acos(cosH)) / 15.0
    }

    private fun asrTime(lat: Double, decl: Double, factor: Double): Double? {
        val latRad = Math.toRadians(lat)
        val angle = -Math.toDegrees(kotlin.math.atan(1.0 / (factor + tan(Math.abs(latRad - decl)))))
        val cosH = (sin(Math.toRadians(angle)) - sin(latRad) * sin(decl)) / (cos(latRad) * cos(decl))
        if (cosH < -1.0 || cosH > 1.0) return null
        return Math.toDegrees(acos(cosH)) / 15.0
    }

    private fun toCalendar(year: Int, month: Int, day: Int, hours: Double): Calendar {
        val cal = Calendar.getInstance()
        val base = Calendar.getInstance()
        base.set(year, month - 1, day, 0, 0, 0)
        base.set(Calendar.MILLISECOND, 0)
        val offset = (hours + base.timeZone.getOffset(base.timeInMillis) / 3600000.0) * 3600000.0
        cal.timeInMillis = base.timeInMillis + Math.round(offset)
        return cal
    }

    fun times(location: KrLocation, year: Int, month: Int, day: Int): List<KrPrayerSlot> {
        val tzHours = Calendar.getInstance().timeZone.getOffset(Calendar.getInstance().apply { set(year, month - 1, day, 12, 0, 0) }.timeInMillis) / 3600000.0
        val jd = julianDate(year, month, day) - location.lon / (15.0 * 24.0)
        val (decl, eqt) = sunPosition(jd)
        val noon = 12.0 - location.lon / 15.0 - eqt + tzHours
        val fajrH = hourAngle(location.lat, decl, FAJR_ANGLE)
        val sunriseH = hourAngle(location.lat, decl, 0.833)
        val ishaH = hourAngle(location.lat, decl, ISHA_ANGLE)
        val asrH = asrTime(location.lat, decl, 2.0)

        val fajr = if (fajrH != null) noon - fajrH else noon - 1.5
        val sunrise = if (sunriseH != null) noon - sunriseH else noon - 0.8
        val dhuhr = noon + 5.0 / 60.0
        val asr = if (asrH != null) noon + asrH else noon + 3.0
        val maghrib = if (sunriseH != null) noon + sunriseH + 7.0 / 60.0 else noon + 0.8
        val isha = if (ishaH != null) noon + ishaH else maghrib + 1.5

        return listOf(
            KrPrayerSlot("sabah", "Sabah", toCalendar(year, month, day, fajr)),
            KrPrayerSlot("gunes", "Güneş", toCalendar(year, month, day, sunrise)),
            KrPrayerSlot("ogle", "Öğle", toCalendar(year, month, day, dhuhr)),
            KrPrayerSlot("ikindi", "İkindi", toCalendar(year, month, day, asr)),
            KrPrayerSlot("aksam", "Akşam", toCalendar(year, month, day, maghrib)),
            KrPrayerSlot("yatsi", "Yatsı", toCalendar(year, month, day, isha))
        )
    }

    fun nextSlot(times: List<KrPrayerSlot>): KrPrayerSlot? {
        val now = System.currentTimeMillis()
        return times.firstOrNull { it.time.timeInMillis > now } ?: times.firstOrNull()
    }

    fun format(cal: Calendar): String = String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
}

object KrHijri {
    private val MONTHS = listOf(
        "Muharrem", "Safer", "Rebiülevvel", "Rebiülahir", "Cemaziyelevvel",
        "Cemaziyelahir", "Recep", "Şaban", "Ramazan", "Şevval", "Zilkade", "Zilhicce"
    )

    private fun gregorianToJd(y: Int, m: Int, d: Int): Double {
        var year = y
        var month = m
        if (month <= 2) {
            year -= 1
            month += 12
        }
        val a = year / 100
        val b = 2 - a + a / 4
        return Math.floor(365.25 * (year + 4716)) + Math.floor(30.6001 * (month + 1)) + d + b - 1524.5
    }

    private fun islamicToJd(year: Int, month: Int, day: Int): Double =
        day + Math.ceil(29.5 * (month - 1)) + (year - 1) * 354 + Math.floor((3 + 11 * year) / 30.0) + 1948439.5 - 1

    fun format(year: Int, month: Int, day: Int): String {
        val jd = Math.floor(gregorianToJd(year, month, day)) + 0.5
        val hy = Math.floor((30 * (jd - 1948440) + 10646) / 10631).toInt()
        val hm = Math.min(12, Math.max(1, Math.ceil((jd - (29 + islamicToJd(hy, 1, 1))) / 29.5).toInt() + 1))
        val hd = (jd - islamicToJd(hy, hm, 1) + 1).toInt()
        return "$hd ${MONTHS[(hm - 1).coerceIn(0, 11)]} $hy"
    }
}
