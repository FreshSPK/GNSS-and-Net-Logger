package com.example.bts

import java.util.Locale
import kotlin.math.*

object BtsGeoUtils {
    private const val EARTH_RADIUS_M = 6371000.0

    /**
     * Haversine great-circle distance in meters between two WGS84 coordinates.
     */
    fun haversineDistanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val a = (sin(dLat / 2).pow(2.0) + cos(rLat1) * cos(rLat2) * sin(dLon / 2).pow(2.0)).coerceIn(0.0, 1.0)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_M * c
    }

    /**
     * Initial bearing (azimuth) from point 1 (UE) to point 2 (BTS) in degrees [0, 360).
     */
    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lon2 - lon1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        val deg = Math.toDegrees(atan2(y, x))
        return (((deg % 360.0) + 360.0) % 360.0).toFloat()
    }

    fun bearingToCardinal(deg: Float, isCs: Boolean): String {
        val dirsCs = arrayOf("S", "SV", "V", "JV", "J", "JZ", "Z", "SZ")
        val dirsEn = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val normDeg = ((deg % 360f) + 360f) % 360f
        val idx = (((normDeg + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
        return if (isCs) dirsCs[idx] else dirsEn[idx]
    }

    /**
     * Free-Space Path Loss (FSPL) in dB: 32.45 + 20*log10(f_MHz) + 20*log10(d_km).
     */
    fun calculateFsplDb(freqMhz: Double?, distanceMeters: Double?): Double? {
        if (freqMhz == null || freqMhz <= 0.0 || distanceMeters == null || distanceMeters < 1.0) return null
        val dKm = distanceMeters / 1000.0
        return 32.45 + 20.0 * log10(freqMhz) + 20.0 * log10(dKm)
    }

    fun formatDistance(meters: Double): String {
        return if (meters < 1000.0) {
            String.format(Locale.US, "%.0f m", meters)
        } else {
            String.format(Locale.US, "%.2f km", meters / 1000.0)
        }
    }

    fun normalizeCzechOperatorPlmn(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        if (digits == "23001" || digits == "2301") return "23001"
        if (digits == "23002" || digits == "2302") return "23002"
        if (digits == "23003" || digits == "2303") return "23003"

        val low = trimmed.lowercase(Locale.ROOT)
        return when {
            low.contains("t-mobile") || low.contains("tmobile") || low.contains("paegas") -> "23001"
            low.contains("o2") || low.contains("eurotel") -> "23002"
            low.contains("vodafone") || low.contains("oskar") -> "23003"
            else -> null
        }
    }

    fun inferOperatorFromFilename(fileName: String?): String? {
        if (fileName.isNullOrBlank()) return null
        val low = fileName.lowercase(Locale.ROOT)
        return when {
            low.startsWith("tlte") || low.startsWith("t5g") || low.startsWith("tgsm") ||
                low.contains("t-mobile") || low.contains("tmobile") ||
                low.contains("23001") || low.contains("230-01") || low.contains("paegas") -> "23001"
            low.startsWith("o2") || low.contains("_o2") || low.contains("o2lte") ||
                low.contains("o25g") || low.contains("23002") || low.contains("230-02") ||
                low.contains("eurotel") -> "23002"
            low.startsWith("vlte") || low.startsWith("v5g") || low.startsWith("vgsm") ||
                low.contains("vodafone") || low.contains("23003") || low.contains("230-03") ||
                low.contains("oskar") -> "23003"
            else -> null
        }
    }

    fun operatorDisplayName(plmn: String): String = when (plmn) {
        "23001" -> "T-Mobile CZ"
        "23002" -> "O2 CZ"
        "23003" -> "Vodafone CZ"
        else -> plmn
    }

    fun mocnPartnerPlmn(plmn: String): String? = when (plmn) {
        "23001" -> "23002"
        "23002" -> "23001"
        else -> null
    }

    fun isValidCzechCoord(lat: Double?, lon: Double?): Boolean {
        if (lat == null || lon == null) return false
        return lat in 48.3..51.2 && lon in 11.9..19.0
    }

    /**
     * Precision ranking for coordinate sources so coarse UE centroids (OpenCelliD / UE logs)
     * never overwrite exact tower pins or official Czech RUIAN cadastre coordinates.
     */
    fun coordSourcePriority(source: String): Int = when (source.uppercase(Locale.ROOT)) {
        "MANUAL" -> 100
        "CLF", "NTM", "KML", "GPX", "GEOJSON", "IMPORT", "DEMO_FEKT" -> 85
        "RUIAN" -> 80
        "OSM_MAST" -> 75
        "CELLMAPPER" -> 70
        "GEOCODER", "NOMINATIM" -> 55
        "BEACONDB" -> 45
        "OPENCELLID" -> 40
        "CELLMAPPER_LOG" -> 25
        else -> 0
    }

    /**
     * Returns true if [source] represents a physical mast / cadastre coordinate (~2–30 m),
     * false if it is a coarse RF coverage centroid (~500–3500 m).
     */
    fun isExactMastCoordSource(source: String): Boolean = when (source.uppercase(Locale.ROOT)) {
        "MANUAL", "CLF", "NTM", "KML", "GPX", "GEOJSON", "IMPORT", "DEMO_FEKT",
        "RUIAN", "OSM_MAST" -> true
        else -> false
    }

    private val PARENS_REGEX = Regex("\\([^)]*\\)")
    private val STREET_PREFIX_REGEX = Regex("\\b(ul\\.|ulice|tř\\.|třída|nám\\.|náměstí)\\s*", RegexOption.IGNORE_CASE)
    private val HOUSE_PREFIX_REGEX = Regex("\\b(č\\.\\s*p\\.|č\\.\\s*o\\.|č\\.\\s*ev\\.)\\s*", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val SLASH_ADDR_REGEX = Regex("^(.+?\\s+\\d+)/\\d+$")
    private val DMS_REGEX = Regex(
        """([NS])?\s*(\d{1,2})\s*[°]\s*(\d{1,2})\s*[']\s*(\d{1,2}(?:[.,]\d+)?)\s*["]?\s*([NS])?""" +
            """[\s,;/]+""" +
            """([EW])?\s*(\d{1,2})\s*[°]\s*(\d{1,2})\s*[']\s*(\d{1,2}(?:[.,]\d+)?)\s*["]?\s*([EW])?""",
        RegexOption.IGNORE_CASE
    )
    private val DM_REGEX = Regex(
        """([NS])?\s*(\d{1,2})\s*[°]\s*(\d{1,2}(?:[.,]\d+)?)\s*[']?\s*([NS])?""" +
            """[\s,;/]+""" +
            """([EW])?\s*(\d{1,2})\s*[°]\s*(\d{1,2}(?:[.,]\d+)?)\s*[']?\s*([EW])?""",
        RegexOption.IGNORE_CASE
    )
    private val DEC_REGEX = Regex(
        """(\d{2}[.,]\d{3,8})\s*[°]?\s*[NS]?[\s,;/]+(\d{2}[.,]\d{3,8})\s*[°]?\s*[EW]?""",
        RegexOption.IGNORE_CASE
    )
    private val BAND_FREQ_REGEX = Regex("""\b(700|800|900|1500|1800|2100|2600|3500|3700)\b""")
    private val BAND_NUM_REGEX = Regex("""[BbNn](\d{1,2})\b""")

    private val MAST_JARGON_KEYWORDS = listOf(
        "stožár", "stozar", "stož.", "příhrad", "prihrad", "betonov", "kotven",
        "komín", "komin", "kom.", "panelák", "panelak", "bytový", "bytovy",
        "indoor", "poutač", "poutac", "vodojem", "vodárn", "vodarn", "silo",
        "věž", "vez", "kostel", "střecha", "strecha", "hala", "haly", "areál",
        "areal", "oc ", "lzs", "tunel", "budova", "hotel", "nemocnice",
        "datacentrum", "škola", "skola", "úřad", "urad", "kancelář", "rozhledna",
        "k.ú.", "k. u.", "p.č.", "parc.", "parcela", "č.p.", "č.ev.", "u nádraží",
        "převaděč", "prevadec", "tv přev", "vysílač", "vysilac", "kopec", "vrch",
        "kóta", "kota", "výšina", "vysina", "rozhledn", "silnice", "dálnice",
        "dalnice", "kolej", "nádraží", "nadrazi", "gymnázium", "gymnazium",
        "stadion", "hřiště", "hriste", "rozvodna", "teplárna", "teplarna",
        "cukrovar", "továrna", "tovarna", "statek", "samota", "v lese", "hájenka",
        "hajenka", "sjezdovka", "rozcestí", "rozcesti", "vodní nádrž"
    )

    private fun stripNotesAndPrefixes(part: String): String {
        return part
            .replace(PARENS_REGEX, " ")
            .replace(STREET_PREFIX_REGEX, "")
            .replace(HOUSE_PREFIX_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    /**
     * Returns true if the GSMweb Umisteni string looks like it carries a street or house number
     * (where RUIAN address matching achieves 2-10m accuracy), rather than only a forest/hill mast description.
     */
    fun hasStreetOrNumberHint(rawUmisteni: String): Boolean {
        val parts = rawUmisteni.split(",").map { stripNotesAndPrefixes(it) }.filter { it.isNotBlank() }
        if (parts.size < 2) return false
        val secondLow = parts[1].lowercase(Locale.ROOT)
        if (MAST_JARGON_KEYWORDS.any { secondLow.contains(it) }) return false
        return parts[1].any { it.isDigit() } || parts[1].length >= 4
    }

    /**
     * Extracts just the municipality name (e.g., "Tišnov" from "Tišnov, TV převaděč")
     * for bounding spatial mast searches (NEVER saved directly as a tower pin).
     */
    fun extractMunicipalityQuery(rawUmisteni: String): String? {
        val firstPart = rawUmisteni.split(",")
            .map { stripNotesAndPrefixes(it) }
            .firstOrNull { it.isNotBlank() } ?: return null
        val base = firstPart.substringBefore(" - ").trim()
        return base.takeIf { it.length >= 2 }
    }

    /**
     * Generates ranked Czech address queries for CUZK RUIAN GeocodeSOE (without ", Czechia").
     * Strictly requires at least a street/locality segment after the municipality so town-center
     * centroids are NEVER stored as exact RUIAN tower pins.
     */
    fun buildRuianAddressQueries(rawUmisteni: String): List<String> {
        val rawParts = rawUmisteni.split(",").map { it.trim() }.filter { it.isNotBlank() }
        if (rawParts.isEmpty()) return emptyList()

        val kept = mutableListOf<String>()
        for ((idx, part) in rawParts.withIndex()) {
            val cleaned = stripNotesAndPrefixes(part)
            if (cleaned.isBlank()) continue
            val low = cleaned.lowercase(Locale.ROOT)
            if (idx == 0) {
                kept.add(cleaned)
                continue
            }
            if (MAST_JARGON_KEYWORDS.any { low.contains(it) }) break
            kept.add(cleaned)
            if (kept.size >= 3) break
        }

        if (kept.size < 2) return emptyList()
        val results = linkedSetOf<String>()
        val cityFull = kept[0]
        val baseCity = cityFull.substringBefore(" - ").trim()
        val streetPart = kept[1]

        // Full form: "Technická 3082/12, Brno" works especially well in RUIAN GeocodeSOE
        results.add("$streetPart, $baseCity")
        results.add("$cityFull, $streetPart")
        // Also try without orientation number if slash notation (e.g., 3082/12 -> 3082)
        val slashMatch = SLASH_ADDR_REGEX.find(streetPart)
        if (slashMatch != null) {
            results.add("${slashMatch.groupValues[1]}, $baseCity")
        }
        return results.filter { it.length >= 2 }.toList()
    }

    /**
     * Strips GSMweb tower construction jargon from Umisteni so Geocoder/Nominatim resolves street & municipality cleanly.
     * Example: "Brno - Královo Pole, Technická 3082/12, indoor v laboratoři FEKT VUT UREL"
     *   -> "Brno - Královo Pole, Technická 3082/12, Czechia"
     */
    fun cleanLocationForGeocoding(rawUmisteni: String): String {
        val parts = rawUmisteni.split(",").map { stripNotesAndPrefixes(it) }.filter { it.isNotBlank() }
        if (parts.isEmpty()) return rawUmisteni

        val kept = mutableListOf<String>()
        for ((idx, part) in parts.withIndex()) {
            val low = part.lowercase(Locale.ROOT)
            if (idx == 0) {
                kept.add(part)
                continue
            }
            val looksLikeMast = MAST_JARGON_KEYWORDS.any { low.contains(it) }
            if (!looksLikeMast) {
                kept.add(part)
            } else {
                break
            }
        }

        val joined = kept.take(2).joinToString(", ")
        return "$joined, Czechia"
    }

    /**
     * Parses Czech coordinates from decimal ("49.34338, 16.40965") or GSMweb DMS
     * ("Loc: 49°20'36.18\"N 16°24'34.73\"E") or DM ("49°20.603'N 16°24.579'E") strings.
     */
    fun parseFlexibleCzechCoords(raw: String): Pair<Double, Double>? {
        val normalized = raw
            .replace("Loc:", "", ignoreCase = true)
            .replace('′', '\'')
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace('″', '"')
            .replace('”', '"')
            .replace('“', '"')
            .trim()
        if (normalized.isBlank()) return null

        // 1. DMS: 49°20'36.18"N 16°24'34.73"E (also allows N/E before or after, decimal comma or dot)
        DMS_REGEX.find(normalized)?.let { m ->
            val nsHem = (m.groupValues[1].ifBlank { m.groupValues[5] }).uppercase(Locale.ROOT)
            val ewHem = (m.groupValues[6].ifBlank { m.groupValues[10] }).uppercase(Locale.ROOT)
            val latDeg = m.groupValues[2].toDoubleOrNull() ?: return null
            val latMin = m.groupValues[3].toDoubleOrNull() ?: return null
            val latSec = m.groupValues[4].replace(',', '.').toDoubleOrNull() ?: return null
            val lonDeg = m.groupValues[7].toDoubleOrNull() ?: return null
            val lonMin = m.groupValues[8].toDoubleOrNull() ?: return null
            val lonSec = m.groupValues[9].replace(',', '.').toDoubleOrNull() ?: return null
            if (latMin >= 60.0 || latSec >= 60.0 || lonMin >= 60.0 || lonSec >= 60.0) return null
            var lat = latDeg + latMin / 60.0 + latSec / 3600.0
            var lon = lonDeg + lonMin / 60.0 + lonSec / 3600.0
            if (nsHem == "S") lat = -lat
            if (ewHem == "W") lon = -lon
            if (isValidCzechCoord(lat, lon)) return lat to lon
        }

        // 2. DM: 49°20.603'N 16°24.579'E
        DM_REGEX.find(normalized)?.let { m ->
            val nsHem = (m.groupValues[1].ifBlank { m.groupValues[4] }).uppercase(Locale.ROOT)
            val ewHem = (m.groupValues[5].ifBlank { m.groupValues[8] }).uppercase(Locale.ROOT)
            val latDeg = m.groupValues[2].toDoubleOrNull() ?: return null
            val latMin = m.groupValues[3].replace(',', '.').toDoubleOrNull() ?: return null
            val lonDeg = m.groupValues[6].toDoubleOrNull() ?: return null
            val lonMin = m.groupValues[7].replace(',', '.').toDoubleOrNull() ?: return null
            if (latMin >= 60.0 || lonMin >= 60.0) return null
            var lat = latDeg + latMin / 60.0
            var lon = lonDeg + lonMin / 60.0
            if (nsHem == "S") lat = -lat
            if (ewHem == "W") lon = -lon
            if (isValidCzechCoord(lat, lon)) return lat to lon
        }

        // 3. Decimal: "49.34338, 16.40965" or "49.34338N 16.40965E"
        DEC_REGEX.find(normalized)?.let { m ->
            val lat = m.groupValues[1].replace(',', '.').toDoubleOrNull()
            val lon = m.groupValues[2].replace(',', '.').toDoubleOrNull()
            if (isValidCzechCoord(lat, lon)) return lat!! to lon!!
        }

        return null
    }

    fun bandToApproxFreqMhz(bandRaw: String): Double? {
        val freqMatch = BAND_FREQ_REGEX.find(bandRaw)?.groupValues?.get(1)
        val bandMatch = BAND_NUM_REGEX.find(bandRaw)?.groupValues?.get(1)
        val key = freqMatch ?: bandMatch ?: bandRaw.filter { it.isDigit() }
        return when (key) {
            "700", "28" -> 768.0
            "800", "20" -> 806.0
            "900", "8" -> 945.0
            "1500", "32" -> 1472.0
            "1800", "3" -> 1845.0
            "2100", "1" -> 2140.0
            "2600", "7", "38" -> 2655.0
            "3500", "78", "42" -> 3550.0
            "3700", "77", "43" -> 3700.0
            else -> key.toDoubleOrNull()?.takeIf { it in 400.0..6000.0 }
        }
    }
}
