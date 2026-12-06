package com.solstice.gmt.data

import android.content.Context
import java.time.Instant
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
    val region: String,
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
    private const val DEFAULT_AIRPORT_CODE = "DEN"

    val REGIONS = listOf("Americas", "Europe", "Asia & Pacific", "Middle East & Africa")

    val ALL_AIRPORTS = listOf(
        // Americas
        Airport("DEN", "Denver International", "Denver", "United States", "Americas", 39.8561, -104.6737, "America/Denver"),
        Airport("JFK", "John F. Kennedy", "New York", "United States", "Americas", 40.6413, -73.7781, "America/New_York"),
        Airport("LAX", "Los Angeles International", "Los Angeles", "United States", "Americas", 33.9416, -118.4085, "America/Los_Angeles"),
        Airport("ORD", "O'Hare International", "Chicago", "United States", "Americas", 41.9742, -87.9073, "America/Chicago"),
        Airport("SFO", "San Francisco International", "San Francisco", "United States", "Americas", 37.6213, -122.3790, "America/Los_Angeles"),
        Airport("MIA", "Miami International", "Miami", "United States", "Americas", 25.7959, -80.2870, "America/New_York"),
        Airport("DFW", "Dallas/Fort Worth", "Dallas", "United States", "Americas", 32.8998, -97.0403, "America/Chicago"),
        Airport("SEA", "Seattle-Tacoma", "Seattle", "United States", "Americas", 47.4502, -122.3088, "America/Los_Angeles"),
        Airport("BOS", "Logan International", "Boston", "United States", "Americas", 42.3656, -71.0096, "America/New_York"),
        Airport("YVR", "Vancouver International", "Vancouver", "Canada", "Americas", 49.1967, -123.1815, "America/Vancouver"),
        Airport("YYZ", "Toronto Pearson", "Toronto", "Canada", "Americas", 43.6777, -79.6248, "America/Toronto"),
        Airport("MEX", "Mexico City International", "Mexico City", "Mexico", "Americas", 19.4363, -99.0721, "America/Mexico_City"),
        Airport("GRU", "São Paulo/Guarulhos", "São Paulo", "Brazil", "Americas", -23.4356, -46.4731, "America/Sao_Paulo"),
        Airport("EZE", "Ministro Pistarini", "Buenos Aires", "Argentina", "Americas", -34.8222, -58.5358, "America/Argentina/Buenos_Aires"),

        // Europe
        Airport("LHR", "Heathrow Airport", "London", "United Kingdom", "Europe", 51.4700, -0.4543, "Europe/London"),
        Airport("CDG", "Charles de Gaulle", "Paris", "France", "Europe", 49.0097, 2.5479, "Europe/Paris"),
        Airport("FRA", "Frankfurt Airport", "Frankfurt", "Germany", "Europe", 50.0379, 8.5622, "Europe/Berlin"),
        Airport("AMS", "Schiphol Airport", "Amsterdam", "Netherlands", "Europe", 52.3105, 4.7683, "Europe/Amsterdam"),
        Airport("MAD", "Adolfo Suárez Barajas", "Madrid", "Spain", "Europe", 40.4839, -3.5680, "Europe/Madrid"),
        Airport("FCO", "Leonardo da Vinci", "Rome", "Italy", "Europe", 41.8003, 12.2389, "Europe/Rome"),
        Airport("ZRH", "Zurich Airport", "Zurich", "Switzerland", "Europe", 47.4582, 8.5555, "Europe/Zurich"),
        Airport("VIE", "Vienna International", "Vienna", "Austria", "Europe", 48.1103, 16.5697, "Europe/Vienna"),
        Airport("ATH", "Athens International", "Athens", "Greece", "Europe", 37.9364, 23.9472, "Europe/Athens"),
        Airport("OSL", "Oslo Gardermoen", "Oslo", "Norway", "Europe", 60.1975, 11.1004, "Europe/Oslo"),
        Airport("CPH", "Copenhagen Airport", "Copenhagen", "Denmark", "Europe", 55.6180, 12.6508, "Europe/Copenhagen"),
        Airport("ARN", "Stockholm Arlanda", "Stockholm", "Sweden", "Europe", 59.6498, 17.9238, "Europe/Stockholm"),
        Airport("DUB", "Dublin Airport", "Dublin", "Ireland", "Europe", 53.4264, -6.2499, "Europe/Dublin"),

        // Asia & Pacific
        Airport("HND", "Haneda Airport", "Tokyo", "Japan", "Asia & Pacific", 35.5494, 139.7798, "Asia/Tokyo"),
        Airport("NRT", "Narita International", "Tokyo", "Japan", "Asia & Pacific", 35.7720, 140.3929, "Asia/Tokyo"),
        Airport("SIN", "Changi Airport", "Singapore", "Singapore", "Asia & Pacific", 1.3644, 103.9915, "Asia/Singapore"),
        Airport("HKG", "Hong Kong International", "Hong Kong", "China", "Asia & Pacific", 22.3080, 113.9185, "Asia/Hong_Kong"),
        Airport("ICN", "Incheon International", "Seoul", "South Korea", "Asia & Pacific", 37.4602, 126.4407, "Asia/Seoul"),
        Airport("PEK", "Beijing Capital", "Beijing", "China", "Asia & Pacific", 40.0799, 116.6031, "Asia/Shanghai"),
        Airport("PVG", "Shanghai Pudong", "Shanghai", "China", "Asia & Pacific", 31.1443, 121.8083, "Asia/Shanghai"),
        Airport("TPE", "Taiwan Taoyuan", "Taipei", "Taiwan", "Asia & Pacific", 25.0797, 121.2342, "Asia/Taipei"),
        Airport("BKK", "Suvarnabhumi Airport", "Bangkok", "Thailand", "Asia & Pacific", 13.6900, 100.7501, "Asia/Bangkok"),
        Airport("KUL", "Kuala Lumpur International", "Kuala Lumpur", "Malaysia", "Asia & Pacific", 2.7456, 101.7099, "Asia/Kuala_Lumpur"),
        Airport("DEL", "Indira Gandhi", "New Delhi", "India", "Asia & Pacific", 28.5562, 77.1000, "Asia/Kolkata"),
        Airport("BOM", "Chhatrapati Shivaji", "Mumbai", "India", "Asia & Pacific", 19.0896, 72.8656, "Asia/Kolkata"),
        Airport("SYD", "Sydney Kingsford Smith", "Sydney", "Australia", "Asia & Pacific", -33.9399, 151.1753, "Australia/Sydney"),
        Airport("MEL", "Melbourne Airport", "Melbourne", "Australia", "Asia & Pacific", -37.6690, 144.8410, "Australia/Melbourne"),
        Airport("AKL", "Auckland Airport", "Auckland", "New Zealand", "Asia & Pacific", -37.0082, 174.7850, "Pacific/Auckland"),

        // Middle East & Africa
        Airport("DXB", "Dubai International", "Dubai", "United Arab Emirates", "Middle East & Africa", 25.2532, 55.3657, "Asia/Dubai"),
        Airport("DOH", "Hamad International", "Doha", "Qatar", "Middle East & Africa", 25.2731, 51.6081, "Asia/Qatar"),
        Airport("AUH", "Zayed International", "Abu Dhabi", "United Arab Emirates", "Middle East & Africa", 24.4330, 54.6511, "Asia/Dubai"),
        Airport("TLV", "Ben Gurion Airport", "Tel Aviv", "Israel", "Middle East & Africa", 32.0055, 34.8854, "Asia/Tel_Aviv"),
        Airport("CAI", "Cairo International", "Cairo", "Egypt", "Middle East & Africa", 30.1219, 31.4056, "Africa/Cairo"),
        Airport("JNB", "O.R. Tambo", "Johannesburg", "South Africa", "Middle East & Africa", -26.1367, 28.2411, "Africa/Johannesburg"),
        Airport("CPT", "Cape Town International", "Cape Town", "South Africa", "Middle East & Africa", -33.9715, 18.6021, "Africa/Johannesburg")
    )

    fun getAirportsForRegion(region: String): List<Airport> {
        return ALL_AIRPORTS.filter { it.region.equals(region, ignoreCase = true) }
    }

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
