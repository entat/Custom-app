package com.example.custom.features.shabbat

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

enum class TzeitAngle(val zenithDegrees: Double, val label: String) {
    STARS_3_MEDIUM(97.083, "7.083° (3 כוכבים בינוניים)"),
    STANDARD_8_5(98.5, "8.5° (צאת הכוכבים סטנדרטי)"),
    STRINGENT_16_1(106.1, "16.1° (שיטה מחמירה)")
}

data class ShabbatWindow(
    val entryTimeMillis: Long,
    val exitTimeMillis: Long,
    val firstAlarmMillis: Long,
    val secondAlarmMillis: Long,
    val sunsetMillis: Long,
    val tzeitMillis: Long
) {
    fun contains(nowMillis: Long): Boolean = nowMillis in entryTimeMillis until exitTimeMillis
}

/**
 * Pure Kotlin NOAA-based solar calculator for accurate Sunset (Shkia) and Nightfall (Tzeit Hakochavim)
 * at any latitude, longitude, date, and timezone without network access.
 */
object SolarZmanimCalculator {

    const val SUNSET_ZENITH = 90.8333

    /**
     * Computes the exact UTC epoch millis for an evening solar event (sunset or tzeit)
     * on the local calendar date of [dateCalendar].
     */
    fun calculateEveningSolarEventMillis(
        dateCalendar: Calendar,
        latitude: Double,
        longitude: Double,
        zenithDegrees: Double
    ): Long? {
        val year = dateCalendar.get(Calendar.YEAR)
        val month = dateCalendar.get(Calendar.MONTH) + 1
        val day = dateCalendar.get(Calendar.DAY_OF_MONTH)

        val utcMidnight = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
        }.timeInMillis

        val jdNoon = toJulianDay(year, month, day)
        val firstPassMin = computeEveningMinutesUtc(jdNoon, latitude, longitude, zenithDegrees)
            ?: return null

        // Second pass using the exact fraction of day for sub-minute precision
        val jdRefined = jdNoon - 0.5 + (firstPassMin / 1440.0)
        val refinedMin = computeEveningMinutesUtc(jdRefined, latitude, longitude, zenithDegrees)
            ?: firstPassMin

        return utcMidnight + (refinedMin * 60_000.0).toLong()
    }

    /**
     * Finds the active Shabbat window (if [nowMillis] is currently inside Shabbat)
     * or the upcoming Shabbat window starting on the next Friday.
     */
    fun getCurrentOrNextShabbatWindow(
        nowMillis: Long,
        latitude: Double,
        longitude: Double,
        timeZone: TimeZone = TimeZone.getDefault(),
        tzeitAngle: TzeitAngle = TzeitAngle.STANDARD_8_5,
        sunsetOffsetMinutes: Int = 0,
        alarmHour: Int = 9,
        alarmMinute: Int = 0,
        alarmRingSeconds: Int = 60,
        alarmGapMinutes: Int = 5
    ): ShabbatWindow? {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val currentDow = cal.get(Calendar.DAY_OF_WEEK)

        // Check if we are on Friday or Saturday of the current week's Shabbat first
        val fridayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            val daysFromFriday = when (currentDow) {
                Calendar.FRIDAY -> 0
                Calendar.SATURDAY -> -1
                else -> (Calendar.FRIDAY - currentDow + 7) % 7
            }
            add(Calendar.DAY_OF_YEAR, daysFromFriday)
        }

        val currentWindow = buildWindowForFriday(
            fridayCal = fridayCal,
            latitude = latitude,
            longitude = longitude,
            timeZone = timeZone,
            tzeitAngle = tzeitAngle,
            sunsetOffsetMinutes = sunsetOffsetMinutes,
            alarmHour = alarmHour,
            alarmMinute = alarmMinute,
            alarmRingSeconds = alarmRingSeconds,
            alarmGapMinutes = alarmGapMinutes
        )

        if (currentWindow != null && nowMillis < currentWindow.exitTimeMillis) {
            return currentWindow
        }

        // Otherwise move to next week's Friday
        val nextFriday = (fridayCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, 7)
        }
        return buildWindowForFriday(
            fridayCal = nextFriday,
            latitude = latitude,
            longitude = longitude,
            timeZone = timeZone,
            tzeitAngle = tzeitAngle,
            sunsetOffsetMinutes = sunsetOffsetMinutes,
            alarmHour = alarmHour,
            alarmMinute = alarmMinute,
            alarmRingSeconds = alarmRingSeconds,
            alarmGapMinutes = alarmGapMinutes
        )
    }

    private fun buildWindowForFriday(
        fridayCal: Calendar,
        latitude: Double,
        longitude: Double,
        timeZone: TimeZone,
        tzeitAngle: TzeitAngle,
        sunsetOffsetMinutes: Int,
        alarmHour: Int,
        alarmMinute: Int,
        alarmRingSeconds: Int,
        alarmGapMinutes: Int
    ): ShabbatWindow? {
        val sunset = calculateEveningSolarEventMillis(
            dateCalendar = fridayCal,
            latitude = latitude,
            longitude = longitude,
            zenithDegrees = SUNSET_ZENITH
        ) ?: return null

        val saturdayCal = (fridayCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, 1)
        }

        val tzeit = calculateEveningSolarEventMillis(
            dateCalendar = saturdayCal,
            latitude = latitude,
            longitude = longitude,
            zenithDegrees = tzeitAngle.zenithDegrees
        ) ?: return null

        val entry = sunset + sunsetOffsetMinutes * 60_000L

        val firstAlarmCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = saturdayCal.timeInMillis
            set(Calendar.HOUR_OF_DAY, alarmHour)
            set(Calendar.MINUTE, alarmMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val firstAlarm = firstAlarmCal.timeInMillis
        val secondAlarm = firstAlarm + (alarmRingSeconds * 1_000L) + (alarmGapMinutes * 60_000L)

        return ShabbatWindow(
            entryTimeMillis = entry,
            exitTimeMillis = tzeit,
            firstAlarmMillis = firstAlarm,
            secondAlarmMillis = secondAlarm,
            sunsetMillis = sunset,
            tzeitMillis = tzeit
        )
    }

    private fun computeEveningMinutesUtc(
        julianDay: Double,
        latitude: Double,
        longitude: Double,
        zenithDegrees: Double
    ): Double? {
        val t = (julianDay - 2451545.0) / 36525.0

        val geomMeanLongSunDeg = (280.46646 + t * (36000.76983 + t * 0.0003032)).modPositive(360.0)
        val geomMeanAnomSunDeg = 357.52911 + t * (35999.05029 - 0.0001537 * t)
        val eccentEarthOrbit = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)

        val sunEqOfCtr = sin(rad(geomMeanAnomSunDeg)) * (1.914602 - t * (0.004817 + 0.000014 * t)) +
            sin(rad(2 * geomMeanAnomSunDeg)) * (0.019993 - 0.000101 * t) +
            sin(rad(3 * geomMeanAnomSunDeg)) * 0.000289

        val sunTrueLongDeg = geomMeanLongSunDeg + sunEqOfCtr
        val sunAppLongDeg = sunTrueLongDeg - 0.00569 - 0.00478 * sin(rad(125.04 - 1934.136 * t))

        val meanObliqEclipticDeg = 23.0 + (26.0 + ((21.448 - t * (46.815 + t * (0.00059 - t * 0.001813)))) / 60.0) / 60.0
        val obliqCorrDeg = meanObliqEclipticDeg + 0.00256 * cos(rad(125.04 - 1934.136 * t))

        val declRad = asin(sin(rad(obliqCorrDeg)) * sin(rad(sunAppLongDeg)))

        val y = tan(rad(obliqCorrDeg / 2.0)).let { it * it }
        val eqOfTimeMin = 4.0 * deg(
            y * sin(2.0 * rad(geomMeanLongSunDeg)) -
                2.0 * eccentEarthOrbit * sin(rad(geomMeanAnomSunDeg)) +
                4.0 * eccentEarthOrbit * y * sin(rad(geomMeanAnomSunDeg)) * cos(2.0 * rad(geomMeanLongSunDeg)) -
                0.5 * y * y * sin(4.0 * rad(geomMeanLongSunDeg)) -
                1.25 * eccentEarthOrbit * eccentEarthOrbit * sin(2.0 * rad(geomMeanAnomSunDeg))
        )

        val latRad = rad(latitude)
        val cosHa = (cos(rad(zenithDegrees)) / (cos(latRad) * cos(declRad))) - tan(latRad) * tan(declRad)
        if (cosHa < -1.0 || cosHa > 1.0) return null

        val haDeg = deg(acos(cosHa))
        val solarNoonUtcMin = 720.0 - 4.0 * longitude - eqOfTimeMin
        return solarNoonUtcMin + 4.0 * haDeg
    }

    private fun toJulianDay(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun rad(deg: Double): Double = deg * PI / 180.0
    private fun deg(rad: Double): Double = rad * 180.0 / PI
    private fun Double.modPositive(m: Double): Double = ((this % m) + m) % m
}
