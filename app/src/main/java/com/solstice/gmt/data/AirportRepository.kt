package com.solstice.gmt.data

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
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

data class ColorwayTheme(
    val id: String,
    val name: String,
    val nightColor: Int,
    val dayColor: Int,
    val accentColor: Int
)

data class SolarTimes(
    val sunriseMinutes: Int, // minutes from midnight at airport
    val sunsetMinutes: Int,  // minutes from midnight at airport
    val solarNoonMinutes: Int,
    val isDaytimeNow: Boolean,
    val airportFormattedTime: String
)

data class NextSolarEvent(
    val label: String,         // "Sunrise" or "Sunset"
    val formattedTime: String, // "HH:mm" in airport's timezone
    val eventInstant: Instant
)

object AirportRepository {
    private const val PREFS_NAME = "solstice_airport_prefs"
    private const val KEY_SELECTED_AIRPORT = "selected_airport_code"
    private const val KEY_RECENT_AIRPORTS = "recent_airport_codes"
    private const val KEY_SELECTED_COLORWAY = "selected_colorway_id"
    private const val DEFAULT_AIRPORT_CODE = "DEN"
    private const val DEFAULT_COLORWAY_ID = "apple_navy_watermelon"
    private const val WORLD_AIRPORTS_ASSET = "airports_world.tsv"
    const val MAX_RECENT_AIRPORTS = 10

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")

    private data class SearchEntry(
        val airport: Airport,
        val codeLower: String,
        val cityNorm: String,
        val nameNorm: String,
        val countryNorm: String,
        val isCurated: Boolean
    )

    @Volatile
    private var cachedWorldMap: Map<String, Airport>? = null

    @Volatile
    private var cachedSearchIndex: List<SearchEntry>? = null

    private val cacheLock = Any()

    // Matches WatchFace.RULES_FROM for consistent standard offset ordering
    private val RULES_FROM: Instant = Instant.parse("2027-01-01T00:00:00Z")

    // Exact geographic regions from tools/WatchFace.java (west to east, north to south)
    val REGIONS = listOf(
        "North America",
        "Latin America & Caribbean",
        "Europe & UTC",
        "Africa",
        "Middle East & Central Asia",
        "Asia",
        "Oceania & Pacific"
    )

    val COLORWAY_THEMES = listOf(
        ColorwayTheme("apple_navy_watermelon", "Navy Blue / Watermelon", 0xFF1C2A39.toInt(), 0xFFE64C4C.toInt(), 0xFFFFD166.toInt()),
        ColorwayTheme("apple_slate_watermelon", "Slate / Watermelon", 0xFF2B2E33.toInt(), 0xFFE64C4C.toInt(), 0xFF4ECDC4.toInt()),
        ColorwayTheme("apple_slate_navy", "Slate / Navy Blue", 0xFF2B2E33.toInt(), 0xFF2A52BE.toInt(), 0xFFFF6B6B.toInt()),
        ColorwayTheme("pixel_moonstone", "Pixel Moonstone", 0xFF3F434E.toInt(), 0xFFB5BFD6.toInt(), 0xFFAEA4E2.toInt()),
        ColorwayTheme("pixel_ivy", "Pixel Ivy", 0xFF434A43.toInt(), 0xFFC7D7CB.toInt(), 0xFFCBE99F.toInt()),
        ColorwayTheme("pixel_porcelain", "Pixel Porcelain", 0xFF47443C.toInt(), 0xFFDFD4BE.toInt(), 0xFFE1E797.toInt()),
        ColorwayTheme("pixel_iris", "Pixel Iris", 0xFF3D4929.toInt(), 0xFF9FAEEF.toInt(), 0xFFCCE26C.toInt()),
        ColorwayTheme("pixel_jade", "Pixel Jade", 0xFF394432.toInt(), 0xFFC0D69A.toInt(), 0xFFE2C87D.toInt()),
        ColorwayTheme("pixel_indigo", "Pixel Indigo", 0xFF353F6B.toInt(), 0xFF84ABF8.toInt(), 0xFFF19BE7.toInt()),
        ColorwayTheme("pixel_peony", "Pixel Peony", 0xFF6B3346.toInt(), 0xFFF27A84.toInt(), 0xFFB69FF9.toInt()),
        ColorwayTheme("classic_cola", "Coca-Cola Classic", 0xFF0B0B0D.toInt(), 0xFFA81B24.toInt(), 0xFFFFFFFF.toInt()),
        ColorwayTheme("blue_cola", "Pepsi", 0xFF1C3B82.toInt(), 0xFF8B2224.toInt(), 0xFFFFFFFF.toInt())
    )

    // Exact 91 airport/UTC entries from tools/WatchFace.java
    val ALL_AIRPORTS = listOf(
        // North America (21)
        Airport("HNL", "Daniel K. Inouye International", "Honolulu", "United States", "North America", 21.32, -157.92, "Pacific/Honolulu"),
        Airport("ANC", "Ted Stevens Anchorage", "Anchorage", "United States", "North America", 61.17, -149.99, "America/Anchorage"),
        Airport("LAS", "Harry Reid International", "Las Vegas", "United States", "North America", 36.08, -115.15, "America/Los_Angeles"),
        Airport("LAX", "Los Angeles International", "Los Angeles", "United States", "North America", 33.94, -118.41, "America/Los_Angeles"),
        Airport("SFO", "San Francisco International", "San Francisco", "United States", "North America", 37.62, -122.38, "America/Los_Angeles"),
        Airport("SEA", "Seattle-Tacoma International", "Seattle", "United States", "North America", 47.45, -122.31, "America/Los_Angeles"),
        Airport("DEN", "Denver International", "Denver", "United States", "North America", 39.86, -104.67, "America/Denver"),
        Airport("PHX", "Phoenix Sky Harbor", "Phoenix", "United States", "North America", 33.43, -112.01, "America/Phoenix"),
        Airport("YVR", "Vancouver International", "Vancouver", "Canada", "North America", 49.19, -123.18, "America/Vancouver"),
        Airport("ORD", "O'Hare International", "Chicago", "United States", "North America", 41.97, -87.91, "America/Chicago"),
        Airport("DFW", "Dallas/Fort Worth", "Dallas", "United States", "North America", 32.90, -97.04, "America/Chicago"),
        Airport("IAH", "George Bush Intercontinental", "Houston", "United States", "North America", 29.98, -95.34, "America/Chicago"),
        Airport("ATL", "Hartsfield-Jackson Atlanta", "Atlanta", "United States", "North America", 33.64, -84.43, "America/New_York"),
        Airport("BOS", "Logan International", "Boston", "United States", "North America", 42.36, -71.01, "America/New_York"),
        Airport("MIA", "Miami International", "Miami", "United States", "North America", 25.79, -80.29, "America/New_York"),
        Airport("YUL", "Montréal-Trudeau", "Montreal", "Canada", "North America", 45.47, -73.74, "America/Toronto"),
        Airport("JFK", "John F. Kennedy", "New York", "United States", "North America", 40.64, -73.78, "America/New_York"),
        Airport("MCO", "Orlando International", "Orlando", "United States", "North America", 28.43, -81.31, "America/New_York"),
        Airport("YYZ", "Toronto Pearson", "Toronto", "Canada", "North America", 43.68, -79.63, "America/Toronto"),
        Airport("IAD", "Dulles International", "Washington", "United States", "North America", 38.95, -77.46, "America/New_York"),
        Airport("YYT", "St. John's International", "St. John's", "Canada", "North America", 47.62, -52.75, "America/St_Johns"),

        // Latin America & Caribbean (10)
        Airport("MEX", "Mexico City International", "Mexico City", "Mexico", "Latin America & Caribbean", 19.44, -99.07, "America/Mexico_City"),
        Airport("BOG", "El Dorado International", "Bogota", "Colombia", "Latin America & Caribbean", 4.70, -74.15, "America/Bogota"),
        Airport("CUN", "Cancún International", "Cancun", "Mexico", "Latin America & Caribbean", 21.04, -86.87, "America/Cancun"),
        Airport("LIM", "Jorge Chávez International", "Lima", "Peru", "Latin America & Caribbean", -12.02, -77.11, "America/Lima"),
        Airport("PTY", "Tocumen International", "Panama City", "Panama", "Latin America & Caribbean", 9.07, -79.38, "America/Panama"),
        Airport("SJU", "Luis Muñoz Marín", "San Juan", "Puerto Rico", "Latin America & Caribbean", 18.44, -66.00, "America/Puerto_Rico"),
        Airport("SCL", "Arturo Merino Benítez", "Santiago", "Chile", "Latin America & Caribbean", -33.39, -70.79, "America/Santiago"),
        Airport("EZE", "Ministro Pistarini", "Buenos Aires", "Argentina", "Latin America & Caribbean", -34.82, -58.54, "America/Argentina/Buenos_Aires"),
        Airport("GIG", "Galeão International", "Rio de Janeiro", "Brazil", "Latin America & Caribbean", -22.81, -43.25, "America/Sao_Paulo"),
        Airport("GRU", "São Paulo/Guarulhos", "Sao Paulo", "Brazil", "Latin America & Caribbean", -23.43, -46.47, "America/Sao_Paulo"),

        // Europe & UTC (17)
        Airport("DUB", "Dublin Airport", "Dublin", "Ireland", "Europe & UTC", 53.43, -6.25, "Europe/Dublin"),
        Airport("LIS", "Humberto Delgado", "Lisbon", "Portugal", "Europe & UTC", 38.77, -9.13, "Europe/Lisbon"),
        Airport("LHR", "Heathrow Airport", "London", "United Kingdom", "Europe & UTC", 51.47, -0.45, "Europe/London"),
        Airport("UTC", "Coordinated Universal Time", "Universal Time", "", "Europe & UTC", 0.0, 0.0, "UTC"),
        Airport("AMS", "Schiphol Airport", "Amsterdam", "Netherlands", "Europe & UTC", 52.31, 4.76, "Europe/Amsterdam"),
        Airport("BCN", "Barcelona-El Prat", "Barcelona", "Spain", "Europe & UTC", 41.30, 2.08, "Europe/Madrid"),
        Airport("CPH", "Copenhagen Airport", "Copenhagen", "Denmark", "Europe & UTC", 55.62, 12.65, "Europe/Copenhagen"),
        Airport("FRA", "Frankfurt Airport", "Frankfurt", "Germany", "Europe & UTC", 50.04, 8.56, "Europe/Berlin"),
        Airport("MAD", "Adolfo Suárez Barajas", "Madrid", "Spain", "Europe & UTC", 40.49, -3.57, "Europe/Madrid"),
        Airport("MUC", "Munich Airport", "Munich", "Germany", "Europe & UTC", 48.35, 11.79, "Europe/Berlin"),
        Airport("CDG", "Charles de Gaulle", "Paris", "France", "Europe & UTC", 49.01, 2.55, "Europe/Paris"),
        Airport("FCO", "Leonardo da Vinci", "Rome", "Italy", "Europe & UTC", 41.80, 12.25, "Europe/Rome"),
        Airport("VIE", "Vienna International", "Vienna", "Austria", "Europe & UTC", 48.11, 16.57, "Europe/Vienna"),
        Airport("ZRH", "Zurich Airport", "Zurich", "Switzerland", "Europe & UTC", 47.46, 8.55, "Europe/Zurich"),
        Airport("ATH", "Athens International", "Athens", "Greece", "Europe & UTC", 37.94, 23.94, "Europe/Athens"),
        Airport("IST", "Istanbul Airport", "Istanbul", "Turkey", "Europe & UTC", 41.26, 28.74, "Europe/Istanbul"),
        Airport("SVO", "Sheremetyevo International", "Moscow", "Russia", "Europe & UTC", 55.97, 37.41, "Europe/Moscow"),

        // Africa (6)
        Airport("LOS", "Murtala Muhammed", "Lagos", "Nigeria", "Africa", 6.58, 3.32, "Africa/Lagos"),
        Airport("CAI", "Cairo International", "Cairo", "Egypt", "Africa", 30.12, 31.41, "Africa/Cairo"),
        Airport("CPT", "Cape Town International", "Cape Town", "South Africa", "Africa", -33.97, 18.60, "Africa/Johannesburg"),
        Airport("JNB", "O.R. Tambo", "Johannesburg", "South Africa", "Africa", -26.14, 28.24, "Africa/Johannesburg"),
        Airport("ADD", "Bole International", "Addis Ababa", "Ethiopia", "Africa", 8.98, 38.80, "Africa/Addis_Ababa"),
        Airport("NBO", "Jomo Kenyatta", "Nairobi", "Kenya", "Africa", -1.32, 36.93, "Africa/Nairobi"),

        // Middle East & Central Asia (9)
        Airport("DOH", "Hamad International", "Doha", "Qatar", "Middle East & Central Asia", 25.27, 51.61, "Asia/Qatar"),
        Airport("JED", "King Abdulaziz", "Jeddah", "Saudi Arabia", "Middle East & Central Asia", 21.68, 39.16, "Asia/Riyadh"),
        Airport("RUH", "King Khalid International", "Riyadh", "Saudi Arabia", "Middle East & Central Asia", 24.96, 46.70, "Asia/Riyadh"),
        Airport("IKA", "Imam Khomeini", "Tehran", "Iran", "Middle East & Central Asia", 35.42, 51.15, "Asia/Tehran"),
        Airport("AUH", "Zayed International", "Abu Dhabi", "UAE", "Middle East & Central Asia", 24.43, 54.65, "Asia/Dubai"),
        Airport("DXB", "Dubai International", "Dubai", "UAE", "Middle East & Central Asia", 25.25, 55.36, "Asia/Dubai"),
        Airport("KBL", "Kabul International", "Kabul", "Afghanistan", "Middle East & Central Asia", 34.57, 69.21, "Asia/Kabul"),
        Airport("KHI", "Jinnah International", "Karachi", "Pakistan", "Middle East & Central Asia", 24.91, 67.16, "Asia/Karachi"),
        Airport("TAS", "Tashkent International", "Tashkent", "Uzbekistan", "Middle East & Central Asia", 41.26, 69.28, "Asia/Tashkent"),

        // Asia (20)
        Airport("BLR", "Kempegowda International", "Bengaluru", "India", "Asia", 13.20, 77.71, "Asia/Kolkata"),
        Airport("DEL", "Indira Gandhi", "Delhi", "India", "Asia", 28.56, 77.10, "Asia/Kolkata"),
        Airport("BOM", "Chhatrapati Shivaji", "Mumbai", "India", "Asia", 19.09, 72.87, "Asia/Kolkata"),
        Airport("KTM", "Tribhuvan International", "Kathmandu", "Nepal", "Asia", 27.70, 85.36, "Asia/Kathmandu"),
        Airport("DAC", "Hazrat Shahjalal", "Dhaka", "Bangladesh", "Asia", 23.84, 90.40, "Asia/Dhaka"),
        Airport("RGN", "Yangon International", "Yangon", "Myanmar", "Asia", 16.91, 96.13, "Asia/Yangon"),
        Airport("BKK", "Suvarnabhumi Airport", "Bangkok", "Thailand", "Asia", 13.69, 100.75, "Asia/Bangkok"),
        Airport("SGN", "Tan Son Nhat", "Ho Chi Minh City", "Vietnam", "Asia", 10.82, 106.66, "Asia/Ho_Chi_Minh"),
        Airport("CGK", "Soekarno-Hatta", "Jakarta", "Indonesia", "Asia", -6.13, 106.66, "Asia/Jakarta"),
        Airport("PEK", "Beijing Capital", "Beijing", "China", "Asia", 40.08, 116.58, "Asia/Shanghai"),
        Airport("CAN", "Guangzhou Baiyun", "Guangzhou", "China", "Asia", 23.39, 113.30, "Asia/Shanghai"),
        Airport("HKG", "Hong Kong International", "Hong Kong", "Hong Kong", "Asia", 22.31, 113.91, "Asia/Hong_Kong"),
        Airport("KUL", "Kuala Lumpur International", "Kuala Lumpur", "Malaysia", "Asia", 2.75, 101.71, "Asia/Kuala_Lumpur"),
        Airport("MNL", "Ninoy Aquino", "Manila", "Philippines", "Asia", 14.51, 121.02, "Asia/Manila"),
        Airport("PVG", "Shanghai Pudong", "Shanghai", "China", "Asia", 31.14, 121.81, "Asia/Shanghai"),
        Airport("SIN", "Changi Airport", "Singapore", "Singapore", "Asia", 1.36, 103.99, "Asia/Singapore"),
        Airport("TPE", "Taiwan Taoyuan", "Taipei", "Taiwan", "Asia", 25.08, 121.23, "Asia/Taipei"),
        Airport("KIX", "Kansai International", "Osaka", "Japan", "Asia", 34.43, 135.24, "Asia/Tokyo"),
        Airport("ICN", "Incheon International", "Seoul", "South Korea", "Asia", 37.46, 126.44, "Asia/Seoul"),
        Airport("HND", "Haneda Airport", "Tokyo", "Japan", "Asia", 35.55, 139.78, "Asia/Tokyo"),

        // Oceania & Pacific (8)
        Airport("PER", "Perth Airport", "Perth", "Australia", "Oceania & Pacific", -31.94, 115.97, "Australia/Perth"),
        Airport("ADL", "Adelaide Airport", "Adelaide", "Australia", "Oceania & Pacific", -34.95, 138.53, "Australia/Adelaide"),
        Airport("BNE", "Brisbane Airport", "Brisbane", "Australia", "Oceania & Pacific", -27.38, 153.12, "Australia/Brisbane"),
        Airport("MEL", "Melbourne Airport", "Melbourne", "Australia", "Oceania & Pacific", -37.67, 144.84, "Australia/Melbourne"),
        Airport("SYD", "Sydney Kingsford Smith", "Sydney", "Australia", "Oceania & Pacific", -33.95, 151.18, "Australia/Sydney"),
        Airport("NOU", "La Tontouta", "Noumea", "New Caledonia", "Oceania & Pacific", -22.01, 166.21, "Pacific/Noumea"),
        Airport("AKL", "Auckland Airport", "Auckland", "New Zealand", "Oceania & Pacific", -37.01, 174.79, "Pacific/Auckland"),
        Airport("TBU", "Fua'amotu International", "Nuku'alofa", "Tonga", "Oceania & Pacific", -21.24, -175.15, "Pacific/Tongatapu")
    )

    private fun standardOffsetMinutes(airport: Airport): Int {
        val rules = ZoneId.of(airport.zoneId).rules
        val next = rules.nextTransition(RULES_FROM)
        val hasDst = next != null && next.instant.isBefore(RULES_FROM.plusSeconds(366L * 86400))
        val offset = if (hasDst) rules.getStandardOffset(RULES_FROM) else rules.getOffset(RULES_FROM)
        return offset.totalSeconds / 60
    }

    /** Matches WatchFace.regionAirports: sorted west to east by standard UTC offset, then A-Z by city. */
    fun getAirportsForRegion(region: String): List<Airport> {
        return ALL_AIRPORTS
            .filter { it.region.equals(region, ignoreCase = true) }
            .sortedWith(compareBy<Airport> { standardOffsetMinutes(it) }.thenBy { it.city })
    }

    private fun normalizeSearchText(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(decomposed, "").lowercase(Locale.ROOT).trim()
    }

    private fun ensureWorldIndexLoaded(context: Context) {
        if (cachedWorldMap != null && cachedSearchIndex != null) return
        synchronized(cacheLock) {
            if (cachedWorldMap != null && cachedSearchIndex != null) return

            val byCode = LinkedHashMap<String, Airport>(5600)
            // Curated regional airports take precedence so they retain exact region and display names
            for (airport in ALL_AIRPORTS) {
                byCode[airport.code.uppercase(Locale.ROOT)] = airport
            }

            try {
                context.applicationContext.assets.open(WORLD_AIRPORTS_ASSET).use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                        reader.forEachLine { line ->
                            if (line.isBlank()) return@forEachLine
                            val parts = line.split('\t')
                            if (parts.size < 7) return@forEachLine
                            val code = parts[0].trim().uppercase(Locale.ROOT)
                            if (code.isEmpty() || byCode.containsKey(code)) return@forEachLine
                            val lat = parts[4].toDoubleOrNull() ?: return@forEachLine
                            val lon = parts[5].toDoubleOrNull() ?: return@forEachLine
                            val zoneId = parts[6].trim()
                            if (zoneId.isEmpty()) return@forEachLine
                            byCode[code] = Airport(
                                code = code,
                                name = parts[1].trim(),
                                city = parts[2].trim(),
                                country = parts[3].trim(),
                                region = "", // Searchable-only; not shown in the curated regional picker
                                lat = lat,
                                lon = lon,
                                zoneId = zoneId
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                // Fall back gracefully to curated airports if asset is unavailable
            }

            val index = byCode.values.map { airport ->
                SearchEntry(
                    airport = airport,
                    codeLower = airport.code.lowercase(Locale.ROOT),
                    cityNorm = normalizeSearchText(airport.city),
                    nameNorm = normalizeSearchText(airport.name),
                    countryNorm = normalizeSearchText(airport.country),
                    isCurated = airport.region.isNotEmpty()
                )
            }

            cachedWorldMap = byCode
            cachedSearchIndex = index
        }
    }

    fun findAirportByCode(context: Context, code: String): Airport? {
        ensureWorldIndexLoaded(context)
        return cachedWorldMap?.get(code.trim().uppercase(Locale.ROOT))
    }

    /**
     * Searches all worldwide international/commercial airports (plus curated hubs & UTC)
     * by IATA airport code, city name, airport name, or country, ranked by match quality.
     */
    fun searchAirports(context: Context, rawQuery: String, limit: Int = 40): List<Airport> {
        val q = normalizeSearchText(rawQuery)
        if (q.isEmpty()) return emptyList()
        ensureWorldIndexLoaded(context)
        val index = cachedSearchIndex ?: return emptyList()

        data class Scored(val entry: SearchEntry, val rank: Int)

        val matches = ArrayList<Scored>()
        for (entry in index) {
            val rank = when {
                entry.codeLower == q -> 0
                entry.cityNorm == q -> 1
                entry.codeLower.startsWith(q) -> 2
                entry.cityNorm.startsWith(q) -> 3
                containsWordPrefix(entry.cityNorm, q) -> 4
                entry.nameNorm.startsWith(q) || containsWordPrefix(entry.nameNorm, q) -> 5
                entry.cityNorm.contains(q) -> 6
                entry.countryNorm.startsWith(q) -> 7
                entry.nameNorm.contains(q) || entry.countryNorm.contains(q) -> 8
                else -> -1
            }
            if (rank >= 0) {
                matches.add(Scored(entry, rank))
            }
        }

        matches.sortWith(
            compareBy<Scored> { it.rank }
                .thenByDescending { it.entry.isCurated }
                .thenBy { it.entry.cityNorm }
                .thenBy { it.entry.codeLower }
        )

        return matches.take(limit).map { it.entry.airport }
    }

    private fun containsWordPrefix(text: String, query: String): Boolean {
        var idx = text.indexOf(query)
        while (idx > 0) {
            val prev = text[idx - 1]
            if (prev == ' ' || prev == '-' || prev == '/' || prev == '\'') return true
            idx = text.indexOf(query, idx + 1)
        }
        return false
    }

    fun getSelectedAirport(context: Context): Airport {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val code = prefs.getString(KEY_SELECTED_AIRPORT, DEFAULT_AIRPORT_CODE) ?: DEFAULT_AIRPORT_CODE
        return findAirportByCode(context, code)
            ?: ALL_AIRPORTS.find { it.code == DEFAULT_AIRPORT_CODE }
            ?: ALL_AIRPORTS.first()
    }

    fun getRecentAirports(context: Context): List<Airport> {
        ensureWorldIndexLoaded(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_RECENT_AIRPORTS, null)
        val codes = if (raw.isNullOrBlank()) {
            listOf(getSelectedAirport(context).code)
        } else {
            raw.split(',').map { it.trim().uppercase(Locale.ROOT) }.filter { it.isNotEmpty() }
        }
        val resolved = LinkedHashMap<String, Airport>()
        for (code in codes) {
            val airport = findAirportByCode(context, code)
            if (airport != null && !resolved.containsKey(airport.code)) {
                resolved[airport.code] = airport
                if (resolved.size >= MAX_RECENT_AIRPORTS) break
            }
        }
        if (resolved.isEmpty()) {
            val current = getSelectedAirport(context)
            resolved[current.code] = current
        }
        return resolved.values.toList()
    }

    fun setSelectedAirport(context: Context, airportCode: String) {
        val normalized = airportCode.trim().uppercase(Locale.ROOT)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existingRaw = prefs.getString(KEY_RECENT_AIRPORTS, null)
        val updatedRecents = ArrayList<String>(MAX_RECENT_AIRPORTS + 1)
        updatedRecents.add(normalized)
        if (!existingRaw.isNullOrBlank()) {
            for (item in existingRaw.split(',')) {
                val c = item.trim().uppercase(Locale.ROOT)
                if (c.isNotEmpty() && c != normalized) {
                    updatedRecents.add(c)
                    if (updatedRecents.size >= MAX_RECENT_AIRPORTS) break
                }
            }
        }
        prefs.edit()
            .putString(KEY_SELECTED_AIRPORT, normalized)
            .putString(KEY_RECENT_AIRPORTS, updatedRecents.joinToString(","))
            .commit()
    }

    fun getSelectedTheme(context: Context): ColorwayTheme {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val id = prefs.getString(KEY_SELECTED_COLORWAY, DEFAULT_COLORWAY_ID) ?: DEFAULT_COLORWAY_ID
        return COLORWAY_THEMES.find { it.id.equals(id, ignoreCase = true) } ?: COLORWAY_THEMES.first()
    }

    fun setSelectedTheme(context: Context, themeId: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_SELECTED_COLORWAY, themeId).apply()
    }

    fun getAirportZoneOffsetSeconds(airport: Airport, now: Instant = Instant.now()): Int {
        val zone = ZoneId.of(airport.zoneId)
        return ZonedDateTime.ofInstant(now, zone).offset.totalSeconds
    }

    fun getAirportFormattedTime(airport: Airport, now: Instant = Instant.now()): String {
        val zone = ZoneId.of(airport.zoneId)
        val zdt = ZonedDateTime.ofInstant(now, zone)
        return zdt.format(DateTimeFormatter.ofPattern("HH:mm"))
    }

    fun getUtcOffsetString(airport: Airport, now: Instant = Instant.now()): String {
        val totalSeconds = getAirportZoneOffsetSeconds(airport, now)
        val hours = totalSeconds / 3600
        val minutes = Math.abs((totalSeconds % 3600) / 60)
        val sign = if (totalSeconds < 0) "−" else "+"
        val absHours = Math.abs(hours)
        val minString = if (minutes == 0) "" else ":${minutes.toString().padStart(2, '0')}"
        return "UTC$sign$absHours$minString"
    }

    fun getWatchRelativeOffsetString(airport: Airport, now: Instant = Instant.now()): String {
        val systemZone = ZoneId.systemDefault()
        val systemZdt = ZonedDateTime.ofInstant(now, systemZone)
        val systemOffsetSeconds = systemZdt.offset.totalSeconds

        val airportOffsetSeconds = getAirportZoneOffsetSeconds(airport, now)

        val diffMinutes = (airportOffsetSeconds - systemOffsetSeconds) / 60
        val diffHours = diffMinutes / 60
        val remMinutes = Math.abs(diffMinutes % 60)

        val sign = if (diffMinutes < 0) "−" else "+"
        val absHours = Math.abs(diffHours)
        val minString = if (remMinutes == 0) "" else ":${remMinutes.toString().padStart(2, '0')}"

        val isDst = systemZone.rules.isDaylightSavings(now)
        val systemOffsetHours = systemOffsetSeconds / 3600
        val tzCode = when {
            isDst && systemOffsetHours == -4 -> "EDT"
            isDst && systemOffsetHours == -5 -> "CDT"
            isDst && systemOffsetHours == -6 -> "MDT"
            isDst && systemOffsetHours == -7 -> "PDT"
            isDst && systemOffsetHours == -8 -> "AKDT"
            !isDst && systemOffsetHours == -5 -> "EST"
            !isDst && systemOffsetHours == -6 -> "CST"
            !isDst && systemOffsetHours == -7 -> "MST"
            !isDst && systemOffsetHours == -8 -> "PST"
            !isDst && systemOffsetHours == -9 -> "AKST"
            !isDst && systemOffsetHours == -10 -> "HST"
            systemOffsetHours == 0 -> "UTC"
            systemOffsetHours == 1 -> if (isDst) "BST" else "CET"
            systemOffsetHours == 2 -> if (isDst) "CEST" else "EET"
            else -> systemZdt.format(DateTimeFormatter.ofPattern("z"))
        }

        return "$tzCode $sign$absHours${minString}H"
    }

    /**
     * Returns a compact day-delta tag ("+1d", "−1d") when the airport's calendar date
     * differs from the watch's local date, or null if both are on the same day.
     */
    fun getDayDeltaLabel(airport: Airport, now: Instant = Instant.now()): String? {
        val localDate = ZonedDateTime.ofInstant(now, ZoneId.systemDefault()).toLocalDate()
        val airportDate = ZonedDateTime.ofInstant(now, ZoneId.of(airport.zoneId)).toLocalDate()
        val diffDays = ChronoUnit.DAYS.between(localDate, airportDate)
        return when {
            diffDays > 0 -> "+${diffDays}d"
            diffDays < 0 -> "−${-diffDays}d"
            else -> null
        }
    }

    /** Milliseconds until the next local midnight in [zone]. */
    fun millisUntilNextMidnight(zone: ZoneId, now: Instant = Instant.now()): Long {
        val nextMidnight = ZonedDateTime.ofInstant(now, zone)
            .toLocalDate()
            .plusDays(1)
            .atStartOfDay(zone)
            .toInstant()
        return (nextMidnight.toEpochMilli() - now.toEpochMilli()).coerceAtLeast(60_000L)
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

        // Shift longitude by 360° across the date line (e.g. Tonga UTC+13 at -175.15°)
        var lon = airport.lon
        while (720.0 - 4.0 * lon + offsetMinutes > 1440.0) lon += 360.0
        while (720.0 - 4.0 * lon + offsetMinutes < 0.0) lon -= 360.0

        // Solar noon in airport local minutes from midnight
        val solarNoonMinutes = (720.0 - 4.0 * lon - eqTime + offsetMinutes).toInt().coerceIn(0, 1439)
        val sunriseMinutes = (solarNoonMinutes - haMin).toInt().coerceIn(0, 1439)
        val sunsetMinutes = (solarNoonMinutes + haMin).toInt().coerceIn(0, 1439)

        val currentAirportMinutes = zdt.hour * 60 + zdt.minute
        val isDaytime = currentAirportMinutes in sunriseMinutes..sunsetMinutes

        val formattedTime = zdt.format(DateTimeFormatter.ofPattern("HH:mm"))

        return SolarTimes(
            sunriseMinutes = sunriseMinutes,
            sunsetMinutes = sunsetMinutes,
            solarNoonMinutes = solarNoonMinutes,
            isDaytimeNow = isDaytime,
            airportFormattedTime = formattedTime
        )
    }

    private fun formatMinutes(minutesFromMidnight: Int): String {
        val clamped = minutesFromMidnight.coerceIn(0, 1439)
        val h = (clamped / 60).toString().padStart(2, '0')
        val m = (clamped % 60).toString().padStart(2, '0')
        return "$h:$m"
    }

    /**
     * Returns the next upcoming Sunrise or Sunset for the airport in its own timezone,
     * or null for UTC (which has no physical location).
     */
    fun getNextSolarEvent(airport: Airport, now: Instant = Instant.now()): NextSolarEvent? {
        if (airport.code.equals("UTC", ignoreCase = true)) return null

        val zone = ZoneId.of(airport.zoneId)
        val zdt = ZonedDateTime.ofInstant(now, zone)
        val todaySolar = calculateSolarTimes(airport, now)
        val currentMinutes = zdt.hour * 60 + zdt.minute

        return when {
            currentMinutes < todaySolar.sunriseMinutes -> {
                val mins = todaySolar.sunriseMinutes
                val eventInstant = zdt.toLocalDate()
                    .atTime(mins / 60, mins % 60)
                    .atZone(zone)
                    .toInstant()
                NextSolarEvent("Sunrise", formatMinutes(mins), eventInstant)
            }
            currentMinutes < todaySolar.sunsetMinutes -> {
                val mins = todaySolar.sunsetMinutes
                val eventInstant = zdt.toLocalDate()
                    .atTime(mins / 60, mins % 60)
                    .atZone(zone)
                    .toInstant()
                NextSolarEvent("Sunset", formatMinutes(mins), eventInstant)
            }
            else -> {
                val tomorrowZdt = zdt.plusDays(1)
                val tomorrowSolar = calculateSolarTimes(airport, tomorrowZdt.toInstant())
                val mins = tomorrowSolar.sunriseMinutes
                val eventInstant = tomorrowZdt.toLocalDate()
                    .atTime(mins / 60, mins % 60)
                    .atZone(zone)
                    .toInstant()
                NextSolarEvent("Sunrise", formatMinutes(mins), eventInstant)
            }
        }
    }
}
