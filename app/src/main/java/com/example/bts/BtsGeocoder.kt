package com.example.bts

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.coroutines.resume

data class BtsGeocodeResult(
    val latitude: Double,
    val longitude: Double,
    val source: String, // "RUIAN", "OSM_MAST", "BEACONDB", "GEOCODER", "NOMINATIM"
    val detail: String = ""
)

object BtsGeocoder {
    private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024 // 2 MB cap (T8)
    private const val NOMINATIM_MIN_INTERVAL_MS = 1100L
    private const val OVERPASS_MIN_INTERVAL_MS = 2000L

    private val nominatimMutex = Mutex()
    private var lastNominatimElapsedMs: Long = 0L

    private val overpassMutex = Mutex()
    private var lastOverpassElapsedMs: Long = 0L

    @Volatile
    private var appVersionName: String = "1.11"

    fun setAppVersion(versionName: String) {
        if (versionName.isNotBlank()) {
            appVersionName = versionName.trim()
        }
    }

    private fun buildUserAgent(version: String = appVersionName): String =
        "GNSSNetLogger/$version (+https://github.com/FreshSPK/GNSS-and-Net-Logger)"

    private fun readBoundedText(stream: InputStream, maxBytes: Int = MAX_RESPONSE_BYTES): String {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        stream.use { input ->
            while (total < maxBytes) {
                val toRead = (maxBytes - total).coerceAtMost(buffer.size)
                val n = input.read(buffer, 0, toRead)
                if (n <= 0) break
                out.write(buffer, 0, n)
                total += n
            }
        }
        return String(out.toByteArray(), StandardCharsets.UTF_8)
    }

    private suspend fun throttleNominatim() {
        nominatimMutex.withLock {
            val now = SystemClock.elapsedRealtime()
            val waitMs = NOMINATIM_MIN_INTERVAL_MS - (now - lastNominatimElapsedMs)
            if (waitMs > 0L && lastNominatimElapsedMs > 0L) {
                delay(waitMs)
            }
            lastNominatimElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    private suspend fun throttleOverpass() {
        overpassMutex.withLock {
            val now = SystemClock.elapsedRealtime()
            val waitMs = OVERPASS_MIN_INTERVAL_MS - (now - lastOverpassElapsedMs)
            if (waitMs > 0L && lastOverpassElapsedMs > 0L) {
                delay(waitMs)
            }
            lastOverpassElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    /**
     * Multi-tier Czech BTS location resolver:
     * 1. Official Czech CUZK RUIAN GeocodeSOE (~2-10m address precision when street/number exists)
     * 2. OpenStreetMap Overpass API physical mast / tower / water tower / chimney lookup (OSM_MAST)
     * 3. BeaconDB Wireless Geolocate API (crowdsourced RF cell centroid, never overwrites exact masts)
     * 4. Android platform Geocoder (strictly when street/address exists)
     * 5. OpenStreetMap Nominatim (CZ address lookup, rejecting municipal administrative centroids)
     */
    suspend fun resolveTowerCoordinates(
        context: Context,
        plmn: String,
        cellId: Long,
        tac: Int,
        band: String,
        rawUmisteni: String,
        searchCenterHint: Pair<Double, Double>? = null
    ): BtsGeocodeResult? {
        val appVer = com.example.SignalLoggerApp.getAppVersionName(context).also { setAppVersion(it) }
        val hasAddressDetail = rawUmisteni.isNotBlank() && BtsGeoUtils.hasStreetOrNumberHint(rawUmisteni)

        if (hasAddressDetail) {
            tryCuZkRuianGeocoder(rawUmisteni)?.let { return it }
            val cleaned = BtsGeoUtils.cleanLocationForGeocoding(rawUmisteni)
            tryPlatformGeocoder(context, cleaned)?.let { (lat, lon) ->
                return BtsGeocodeResult(lat, lon, "GEOCODER")
            }
            tryNominatimGeocoder(appVer, cleaned)?.let { (lat, lon) ->
                return BtsGeocodeResult(lat, lon, "NOMINATIM")
            }
        } else if (rawUmisteni.isNotBlank()) {
            // Rural / hill / non-street site (e.g. "Tišnov, TV převaděč"):
            // Use municipality ONLY as spatial center for Overpass physical mast lookup — NEVER save town center!
            val anchor = searchCenterHint ?: fetchMunicipalityCenterForSearch(rawUmisteni)
            if (anchor != null) {
                tryOverpassMastLookup(rawUmisteni, anchor.first, anchor.second)?.let { return it }
            }
        }

        if (cellId > 0L) {
            tryBeaconDbGeolocate(plmn, cellId, tac, band)?.let { return it }
        }

        return null
    }

    /**
     * Backward-compatible address-only Czech geocoding helper.
     */
    suspend fun geocodeCzechLocation(context: Context, rawUmisteni: String): Pair<Double, Double>? {
        if (rawUmisteni.isBlank()) return null
        val appVer = com.example.SignalLoggerApp.getAppVersionName(context).also { setAppVersion(it) }
        if (BtsGeoUtils.hasStreetOrNumberHint(rawUmisteni)) {
            tryCuZkRuianGeocoder(rawUmisteni)?.let { return it.latitude to it.longitude }
            val query = BtsGeoUtils.cleanLocationForGeocoding(rawUmisteni)
            tryPlatformGeocoder(context, query)?.let { return it }
            tryNominatimGeocoder(appVer, query)?.let { return it }
        } else {
            val anchor = fetchMunicipalityCenterForSearch(rawUmisteni)
            if (anchor != null) {
                tryOverpassMastLookup(rawUmisteni, anchor.first, anchor.second)?.let {
                    return it.latitude to it.longitude
                }
            }
        }
        return null
    }

    internal suspend fun tryCuZkRuianGeocoder(
        rawUmisteni: String,
        minScore: Double = 68.0
    ): BtsGeocodeResult? = withContext(Dispatchers.IO) {
        val queries = BtsGeoUtils.buildRuianAddressQueries(rawUmisteni)
        for (q in queries) {
            var conn: HttpURLConnection? = null
            try {
                val encoded = URLEncoder.encode(q, "UTF-8")
                val url = URL(
                    "https://ags.cuzk.gov.cz/arcgis/rest/services/RUIAN/MapServer/exts/GeocodeSOE/findAddressCandidates" +
                        "?SingleLine=$encoded&outSR=4326&maxLocations=3&f=json"
                )
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("User-Agent", buildUserAgent())
                }
                if (conn.responseCode == 200) {
                    val body = readBoundedText(conn.inputStream)
                    val parsed = parseCuZkRuianResponse(body, minScore, rejectMunicipalityOnly = true)
                    if (parsed != null) return@withContext parsed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Try next query variant
            } finally {
                conn?.disconnect()
            }
        }
        null
    }

    /**
     * Resolves a municipality name to its center strictly for bounding an Overpass physical mast query.
     * Never persisted as a BTS tower coordinate.
     */
    internal suspend fun fetchMunicipalityCenterForSearch(rawUmisteni: String): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        val city = BtsGeoUtils.extractMunicipalityQuery(rawUmisteni) ?: return@withContext null
        var conn: HttpURLConnection? = null
        try {
            val encoded = URLEncoder.encode(city, "UTF-8")
            val url = URL(
                "https://ags.cuzk.gov.cz/arcgis/rest/services/RUIAN/MapServer/exts/GeocodeSOE/findAddressCandidates" +
                    "?SingleLine=$encoded&outSR=4326&maxLocations=1&f=json"
            )
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("User-Agent", buildUserAgent())
            }
            if (conn.responseCode == 200) {
                val body = readBoundedText(conn.inputStream)
                val res = parseCuZkRuianResponse(body, minScore = 60.0, rejectMunicipalityOnly = false)
                if (res != null) return@withContext res.latitude to res.longitude
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        } finally {
            conn?.disconnect()
        }
        null
    }

    internal fun parseCuZkRuianResponse(
        jsonBody: String,
        minScore: Double = 68.0,
        rejectMunicipalityOnly: Boolean = true
    ): BtsGeocodeResult? {
        return try {
            val root = JSONObject(jsonBody)
            val candidates = root.optJSONArray("candidates") ?: return null
            var best: BtsGeocodeResult? = null
            var bestScore = minScore - 0.001
            for (i in 0 until candidates.length()) {
                val cand = candidates.optJSONObject(i) ?: continue
                val score = cand.optDouble("score", 0.0)
                if (score <= bestScore) continue
                val loc = cand.optJSONObject("location") ?: continue
                val lon = loc.optDouble("x", Double.NaN)
                val lat = loc.optDouble("y", Double.NaN)
                if (!BtsGeoUtils.isValidCzechCoord(lat, lon)) continue
                val matchedAddr = cand.optString("address", "").trim()
                if (rejectMunicipalityOnly) {
                    val hasComma = matchedAddr.contains(',')
                    val hasDigit = matchedAddr.any { it.isDigit() }
                    if (!hasComma && !hasDigit) continue
                }
                bestScore = score
                best = BtsGeocodeResult(
                    latitude = lat,
                    longitude = lon,
                    source = "RUIAN",
                    detail = matchedAddr
                )
            }
            best
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Queries OpenStreetMap Overpass API within 6 km of [centerLat]/[centerLon] for physical telecom masts,
     * TV repeaters, water towers, chimneys, or churches matching the GSMweb description.
     */
    internal suspend fun tryOverpassMastLookup(
        rawUmisteni: String,
        centerLat: Double,
        centerLon: Double
    ): BtsGeocodeResult? = withContext(Dispatchers.IO) {
        if (!BtsGeoUtils.isValidCzechCoord(centerLat, centerLon)) return@withContext null
        val latS = String.format(Locale.US, "%.5f", centerLat)
        val lonS = String.format(Locale.US, "%.5f", centerLon)
        val query = "[out:json][timeout:8];(" +
            "nwr(around:6000,$latS,$lonS)[\"man_made\"~\"mast|tower|communications_tower|water_tower|chimney|silo\"];" +
            "nwr(around:6000,$latS,$lonS)[\"telecom\"~\"mast|antenna|tower\"];" +
            ");out center tags 60;"
        val postBody = "data=" + URLEncoder.encode(query, "UTF-8")

        for (attempt in 0 until 3) {
            throttleOverpass()
            var conn: HttpURLConnection? = null
            try {
                val url = URL("https://overpass-api.de/api/interpreter")
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 6000
                    readTimeout = 8000
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    setRequestProperty("User-Agent", buildUserAgent())
                }
                conn.outputStream.use { os -> os.write(postBody.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code == 200) {
                    val body = readBoundedText(conn.inputStream)
                    return@withContext parseOverpassMastResponse(body, rawUmisteni, centerLat, centerLon)
                }
                if ((code == 429 || code == 504) && attempt < 2) {
                    delay(2000L * (1 shl attempt))
                    continue
                }
                return@withContext null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@withContext null
            } finally {
                conn?.disconnect()
            }
        }
        null
    }

    internal fun parseOverpassMastResponse(
        jsonBody: String,
        rawUmisteni: String,
        centerLat: Double,
        centerLon: Double
    ): BtsGeocodeResult? {
        return try {
            val root = JSONObject(jsonBody)
            val elements = root.optJSONArray("elements") ?: return null
            if (elements.length() == 0) return null

            val descLow = rawUmisteni.lowercase(Locale.ROOT)
            val wantsRepeater = descLow.contains("převaděč") || descLow.contains("prevadec") || descLow.contains("tv") || descLow.contains("vysílač") || descLow.contains("vysilac")
            val wantsWater = descLow.contains("vodojem") || descLow.contains("vodárn") || descLow.contains("vodarn")
            val wantsChimney = descLow.contains("komín") || descLow.contains("komin") || descLow.contains("teplárn") || descLow.contains("cukrovar")
            val wantsSilo = descLow.contains("silo")
            val wantsLookout = descLow.contains("rozhledn") || descLow.contains("vyhlíd")
            val wantsChurch = descLow.contains("kostel")

            val placeTokens = rawUmisteni.split(',', ' ', '-', '/')
                .map { it.trim().lowercase(Locale.ROOT) }
                .filter {
                    it.length >= 4 &&
                        it !in setOf("stožár", "stozar", "příhradový", "betonový", "kotvený", "vysílač", "převaděč", "vodojem", "vodárna")
                }
                .distinct()

            data class ScoredMast(val lat: Double, val lon: Double, val score: Int, val label: String)
            val candidates = mutableListOf<ScoredMast>()

            for (i in 0 until elements.length()) {
                val el = elements.optJSONObject(i) ?: continue
                val center = el.optJSONObject("center")
                val lat = el.optDouble("lat", center?.optDouble("lat", Double.NaN) ?: Double.NaN)
                val lon = el.optDouble("lon", center?.optDouble("lon", Double.NaN) ?: Double.NaN)
                if (!BtsGeoUtils.isValidCzechCoord(lat, lon)) continue

                val tags = el.optJSONObject("tags") ?: continue
                val manMade = tags.optString("man_made", "").lowercase(Locale.ROOT)
                val towerType = tags.optString("tower:type", "").lowercase(Locale.ROOT)
                val telecom = tags.optString("telecom", "").lowercase(Locale.ROOT)
                val name = tags.optString("name", "").trim()
                val description = tags.optString("description", "").trim()
                val combined = "$name $description ${tags.optString("operator", "")} $manMade $towerType $telecom".lowercase(Locale.ROOT)

                var score = 0
                val isCommTower = towerType.contains("communication") || towerType.contains("television") ||
                    towerType.contains("radio") || manMade == "communications_tower" || telecom.isNotEmpty()
                if (isCommTower) score += 4

                if (wantsRepeater && (towerType.contains("television") || towerType.contains("radio") ||
                        combined.contains("převaděč") || combined.contains("prevadec") || combined.contains("vysílač") || isCommTower)
                ) {
                    score += 8
                }
                if (wantsWater && manMade == "water_tower") score += 10
                if (wantsChimney && manMade == "chimney") score += 10
                if (wantsSilo && manMade == "silo") score += 10
                if (wantsLookout && (towerType.contains("observation") || combined.contains("rozhled"))) score += 10
                if (wantsChurch && (combined.contains("kostel") || combined.contains("church"))) score += 8

                var tokenMatches = 0
                for (tok in placeTokens) {
                    if (combined.contains(tok)) tokenMatches++
                }
                score += tokenMatches * 5

                // Slight proximity tie-breaker within the 6 km radius
                val distM = BtsGeoUtils.haversineDistanceMeters(centerLat, centerLon, lat, lon)
                if (distM <= 3500.0) score += 1

                if (score >= 5) {
                    candidates.add(
                        ScoredMast(
                            lat = lat,
                            lon = lon,
                            score = score,
                            label = name.ifBlank { "$manMade ${towerType}".trim() }
                        )
                    )
                }
            }

            if (candidates.isEmpty()) return null
            candidates.sortByDescending { it.score }
            val top = candidates.first()
            // Require clear distinction or matching landmark tags (don't pick blindly among tied ambiguous chimneys)
            val tiedTopCount = candidates.count { it.score == top.score }
            if (tiedTopCount > 1 && top.score < 10) return null

            BtsGeocodeResult(
                latitude = top.lat,
                longitude = top.lon,
                source = "OSM_MAST",
                detail = top.label.ifBlank { "OSM telecom mast" }
            )
        } catch (_: Exception) {
            null
        }
    }

    internal suspend fun tryBeaconDbGeolocate(
        plmn: String,
        cellId: Long,
        tac: Int,
        band: String
    ): BtsGeocodeResult? = withContext(Dispatchers.IO) {
        if (cellId <= 0L) return@withContext null
        val plmnsToTry = buildList {
            val norm = BtsGeoUtils.normalizeCzechOperatorPlmn(plmn)
            if (norm != null) {
                add(norm)
                BtsGeoUtils.mocnPartnerPlmn(norm)?.let { add(it) }
            }
        }
        val radioType = inferBeaconDbRadioType(band)

        for (targetPlmn in plmnsToTry) {
            val mnc = targetPlmn.drop(3).toIntOrNull() ?: continue
            var conn: HttpURLConnection? = null
            try {
                val towerJson = JSONObject().apply {
                    put("mobileCountryCode", 230)
                    put("mobileNetworkCode", mnc)
                    put("cellId", cellId)
                    put("radioType", radioType)
                    if (tac > 0) put("locationAreaCode", tac)
                }
                val payload = JSONObject().apply {
                    put("cellTowers", JSONArray().put(towerJson))
                }.toString()

                val url = URL("https://api.beacondb.net/v1/geolocate")
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("User-Agent", buildUserAgent())
                }
                conn.outputStream.use { os ->
                    os.write(payload.toByteArray(Charsets.UTF_8))
                }
                if (conn.responseCode == 200) {
                    val body = readBoundedText(conn.inputStream)
                    val parsed = parseBeaconDbResponse(body)
                    if (parsed != null) return@withContext parsed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Try MOCN partner or continue to next tier
            } finally {
                conn?.disconnect()
            }
        }
        null
    }

    internal fun parseBeaconDbResponse(jsonBody: String, maxAccuracyMeters: Double = 5000.0): BtsGeocodeResult? {
        return try {
            val root = JSONObject(jsonBody)
            val loc = root.optJSONObject("location") ?: return null
            val lat = loc.optDouble("lat", Double.NaN)
            val lon = loc.optDouble("lng", Double.NaN)
            val acc = root.optDouble("accuracy", 9999.0)
            if (!BtsGeoUtils.isValidCzechCoord(lat, lon)) return null
            if (acc > maxAccuracyMeters) return null
            BtsGeocodeResult(
                latitude = lat,
                longitude = lon,
                source = "BEACONDB",
                detail = "±${acc.toInt()}m"
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun inferBeaconDbRadioType(bandRaw: String): String {
        val low = bandRaw.lowercase(Locale.ROOT)
        return when {
            low.contains("5g") || low.contains("nr") || low.contains("3500") ||
                low.contains("3700") || low.contains("n78") -> "nr"
            low.contains("umts") || low.contains("3g") || low.contains("wcdma") -> "wcdma"
            low.contains("gsm") || low.contains("2g") -> "gsm"
            else -> "lte"
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun tryPlatformGeocoder(context: Context, query: String): Pair<Double, Double>? {
        if (!Geocoder.isPresent()) return null
        return try {
            val geocoder = Geocoder(context, Locale.forLanguageTag("cs-CZ"))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    try {
                        geocoder.getFromLocationName(
                            query,
                            3,
                            48.4, 12.0, 51.1, 18.95,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(addresses: MutableList<Address>) {
                                    val valid = addresses.firstOrNull {
                                        BtsGeoUtils.isValidCzechCoord(it.latitude, it.longitude) &&
                                            (!it.thoroughfare.isNullOrBlank() || !it.featureName.isNullOrBlank())
                                    }
                                    if (cont.isActive) {
                                        cont.resume(valid?.let { it.latitude to it.longitude })
                                    }
                                }

                                override fun onError(errorMessage: String?) {
                                    if (cont.isActive) cont.resume(null)
                                }
                            }
                        )
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            } else {
                withContext(Dispatchers.IO) {
                    val list = geocoder.getFromLocationName(query, 3, 48.4, 12.0, 51.1, 18.95)
                    val valid = list?.firstOrNull {
                        BtsGeoUtils.isValidCzechCoord(it.latitude, it.longitude) &&
                            (!it.thoroughfare.isNullOrBlank() || !it.featureName.isNullOrBlank())
                    }
                    valid?.let { it.latitude to it.longitude }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun tryNominatimGeocoder(appVersion: String, query: String): Pair<Double, Double>? {
        return withContext(Dispatchers.IO) {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = URL("https://nominatim.openstreetmap.org/search?format=json&limit=3&countrycodes=cz&addressdetails=1&q=$encoded")
            for (attempt in 0 until 3) {
                throttleNominatim()
                var conn: HttpURLConnection? = null
                try {
                    conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 5000
                        readTimeout = 5000
                        setRequestProperty("User-Agent", buildUserAgent(appVersion))
                    }
                    val code = conn.responseCode
                    if (code == 200) {
                        val body = readBoundedText(conn.inputStream)
                        val arr = JSONArray(body)
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val osmClass = obj.optString("class", "").lowercase(Locale.ROOT)
                            val osmType = obj.optString("type", "").lowercase(Locale.ROOT)
                            // Reject municipal/administrative center centroids
                            if (osmClass in setOf("boundary", "place") ||
                                osmType in setOf("administrative", "city", "town", "village", "municipality", "county")
                            ) {
                                continue
                            }
                            val lat = obj.optString("lat").toDoubleOrNull()
                            val lon = obj.optString("lon").toDoubleOrNull()
                            if (BtsGeoUtils.isValidCzechCoord(lat, lon)) {
                                return@withContext Pair(lat!!, lon!!)
                            }
                        }
                        return@withContext null
                    }
                    if ((code == 429 || code == 504) && attempt < 2) {
                        delay(1500L * (1 shl attempt))
                        continue
                    }
                    return@withContext null
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    return@withContext null
                } finally {
                    conn?.disconnect()
                }
            }
            null
        }
    }
}
