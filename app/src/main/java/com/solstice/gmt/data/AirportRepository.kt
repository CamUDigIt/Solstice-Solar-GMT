package com.solstice.gmt.data

import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

data class Airport(
    val code: String,
    val name: String,
    val city: String,
    val country: String,
    val lat: Double,
    val lon: Double,
    val zoneId: String
)

data class SolarTimes(
    val sunriseMinutes: Int, // minutes from midnight
    val sunsetMinutes: Int,  // minutes from midnight
    val solarNoonMinutes: Int,
    val isDaytimeNow: Boolean,
    val localFormattedTime: String
)

object AirportRepository {
    private const val PREFS_NAME = "solstice_airport_prefs"
    private const val KEY_SELECTED_AIRPORT = "selected_airport_code"
    private const val DEFAULT_AIRPORT_CODE = "LHR"

    val ALL_AIRPORTS = listOf(
        Airport("LHR", "Heathrow Airport", "London", "United Kingdom", 51.4700, -0.4543, "Europe/London"),
        Airport("CDG", "Charles de Gaulle", "Paris", "France", 49.0097, 2.5479, "Europe/Paris"),
        Airport("FRA", "Frankfurt Airport", "Frankfurt", "Germany", 50.0379, 8.5622, "Europe/Berlin"),
        Airport("AMS", "Schiphol Airport", "Amsterdam", "Netherlands", 52.3105, 4.7683, "Europe/Amsterdam"),
        Airport("JFK", "John F. Kennedy", "New York", "United States", 40.6413, -73.7781, "America/New_York"),
        Airport("LAX", "Los Angeles International", "Los Angeles", "United States", 33.9416, -118.4085, "America/Los_Angeles"),
        Airport("ORD", "O'Hare International", "Chicago", "United States", 41.9742, -87.9073, "America/Chicago"),
        Airport("DEN", "Denver International", "Denver", "United States", 39.8561, -104.6737, "America/Denver"),
        Airport("SFO", "San Francisco International", "San Francisco", "United States", 37.6213, -122.3790, "America/Los_Angeles"),
        Airport("HND", "Haneda Airport", "Tokyo", "Japan", 35.5494, 139.7798, "Asia/Tokyo"),
        Airport("SIN", "Changi Airport", "Singapore", "Singapore", 1.3644, 103.9915, "Asia/Singapore"),
        Airport("HKG", "Hong Kong International", "Hong Kong", "China", 22.3080, 113.9185, "Asia/Hong_Kong"),
        Airport("DXB", "Dubai International", "Dubai", "United Arab Emirates", 25.2532, 55.3657, "Asia/Dubai"),
        Airport("SYD", "Sydney Kingsford Smith", "Sydney", "Australia", -33.9399, 151.1753, "Australia/Sydney")
    )

    fun getSelectedAirport(context: Context): Airport {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val code = prefs.getString(KEY_SELECTED_AIRPORT, DEFAULT_AIRPORT_CODE) ?: DEFAULT_AIRPORT_CODE
        return ALL_AIRPORTS.find { it.code.equals(code, ignoreCase = true) } ?: ALL_AIRPORTS.first()
    }

    fun setSelectedAirport(context: Context, airportCode: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_SELECTED_AIRPORT, airportCode).apply()
    }

    /**
     * NOAA Solar Equation Math
     * Computes exact sunrise, sunset, and solar noon for any airport location.
     */
    fun calculateSolarTimes(airport: Airport, now: Instant = Instant.now()): SolarTimes {
        val zone = ZoneId.of(airport.zoneId)
        val zdt = ZonedDateTime.ofInstant(now, zone)
        val dayOfYear = zdt.dayOfYear
        val latRad = Math.toRadians(airport.lat)

        // Fractional year gamma (radians)
        val gamma = 2.0 * Math.PI / 365.0 * (dayOfYear - 1 + (zdt.hour - 12) / 24.0)

        // Equation of time (minutes)
        val eqTime = 229.18 * (0.000075 + 0.001868 * cos(gamma) - 0.032077 * sin(gamma)
                - 0.014615 * cos(2.0 * gamma) - 0.040849 * sin(2.0 * gamma))

        // Solar declination (radians)
        val decl = 0.006918 - 0.399912 * cos(gamma) + 0.070257 * sin(gamma) -
                0.006758 * cos(2.0 * gamma) + 0.000907 * sin(2.0 * gamma) -
                0.002697 * cos(3.0 * gamma) + 0.00148 * sin(3.0 * gamma)

        // Hour angle for sunrise/sunset (90.833 deg solar zenith)
        val cosHA = cos(Math.toRadians(90.833)) / (cos(latRad) * cos(decl)) - tan(latRad) * tan(decl)
        val clampedCosHA = cosHA.coerceIn(-1.0, 1.0)
        val haDeg = Math.toDegrees(acos(clampedCosHA))
        val haMin = haDeg * 4.0

        // Timezone offset in minutes
        val offsetMinutes = zdt.offset.totalSeconds / 60

        // Solar noon in local minutes from midnight
        val solarNoonMinutes = (720.0 - 4.0 * airport.lon - eqTime + offsetMinutes).toInt().coerceIn(0, 1439)
        val sunriseMinutes = (solarNoonMinutes - haMin).toInt().coerceIn(0, 1439)
        val sunsetMinutes = (solarNoonMinutes + haMin).toInt().coerceIn(0, 1439)

        val currentLocalMinutes = zdt.hour * 60 + zdt.minute
        val isDaytime = currentLocalMinutes in sunriseMinutes..sunsetMinutes

        val formatter = DateTimeFormatter.ofPattern("HH:mm")
        val formattedTime = zdt.format(formatter)

        return SolarTimes(
            sunriseMinutes = sunriseMinutes,
            sunsetMinutes = sunsetMinutes,
            solarNoonMinutes = solarNoonMinutes,
            isDaytimeNow = isDaytime,
            localFormattedTime = formattedTime
        )
    }
}
