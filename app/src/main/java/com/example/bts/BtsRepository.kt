package com.example.bts

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.db.AppDatabase
import com.example.data.db.BtsDao
import com.example.data.db.BtsTowerEntity
import com.example.data.db.OperatorBtsStats
import com.example.model.BtsCoverage
import com.example.model.BtsMatchInfo
import com.example.model.SimCellInfo
import com.example.security.BtsDensityResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.cos

data class BtsImportProgress(
    val isImporting: Boolean = false,
    val fileName: String = "",
    val processedLines: Int = 0,
    val importedCount: Int = 0
)

data class BatchGeocodeSummary(
    val attempted: Int = 0,
    val resolved: Int = 0,
    val propagatedCount: Int = 0,
    val ruianCount: Int = 0,
    val osmMastCount: Int = 0,
    val beaconDbCount: Int = 0,
    val fallbackCount: Int = 0
)

class BtsRepository(
    private val context: Context,
    private val btsDao: BtsDao,
    private val db: AppDatabase? = null
) {
    private val prefs = context.getSharedPreferences("signal_logger_prefs", Context.MODE_PRIVATE)

    val operatorStats: Flow<List<OperatorBtsStats>> = btsDao.observeOperatorStats()
    val districtCodes: Flow<List<String>> = btsDao.observeDistrictCodes()

    private val _importProgress = MutableStateFlow(BtsImportProgress())
    val importProgress: StateFlow<BtsImportProgress> = _importProgress.asStateFlow()

    private val isGeocodingFlag = AtomicBoolean(false)
    private val _isGeocoding = MutableStateFlow(false)
    val isGeocoding: StateFlow<Boolean> = _isGeocoding.asStateFlow()

    private val _geocodeProgress = MutableStateFlow(0 to 0)
    val geocodeProgress: StateFlow<Pair<Int, Int>> = _geocodeProgress.asStateFlow()

    private val attemptedGeocodeMs = ConcurrentHashMap<String, Long>()
    private val geocodeRetryCooldownMs = 10 * 60 * 1000L
    private data class CoverageCacheEntry(val lat: Double, val lon: Double, val atMs: Long, val coverage: BtsCoverage)
    private val coverageCache = ConcurrentHashMap<String, CoverageCacheEntry>()

    suspend fun seedBundledSampleIfNeeded() = withContext(Dispatchers.IO) {
        val alreadySeeded = prefs.getBoolean("bts_samples_seeded_v15", false)
        if (alreadySeeded) return@withContext
        val existingCount = btsDao.getTotalCount()
        if (existingCount > 0) {
            prefs.edit().putBoolean("bts_samples_seeded_v15", true).apply()
            return@withContext
        }
        val res = runCatching { importBundledSamples() }.getOrNull()
        if (res != null && res.importedCount > 0) {
            prefs.edit().putBoolean("bts_samples_seeded_v15", true).apply()
        }
    }

    suspend fun importBundledSamples(): BtsImportResult = withContext(Dispatchers.IO) {
        _importProgress.value = BtsImportProgress(isImporting = true, fileName = "tlte_sample.csv + o2lte_sample.csv")
        try {
            var totalLines = 0
            var imported = 0
            var coords = 0
            var skipped = 0
            val ops = mutableSetOf<String>()
            val start = System.currentTimeMillis()

            val assets = listOf(
                Triple("bts_samples/tlte_sample.csv", "23001", "T-Mobile CZ Sample"),
                Triple("bts_samples/o2lte_sample.csv", "23002", "O2 CZ Sample")
            )
            for ((assetPath, plmn, label) in assets) {
                try {
                    context.assets.open(assetPath).use { stream ->
                        val res = BtsCsvImporter.importStream(
                            inputStream = stream,
                            btsDao = btsDao,
                            defaultOperatorPlmn = plmn,
                            fileNameHint = assetPath,
                            replaceOperator = false,
                            db = db
                        ) { proc, imp ->
                            _importProgress.value = BtsImportProgress(true, label, totalLines + proc, imported + imp)
                        }
                        totalLines += res.totalLines
                        imported += res.importedCount
                        coords += res.withCoordsCount
                        skipped += res.skippedCount
                        ops.addAll(res.operatorsFound)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
            btsDao.propagateKnownSiteCoordinates()
            attemptedGeocodeMs.clear()
            BtsImportResult(
                totalLines = totalLines,
                importedCount = imported,
                withCoordsCount = coords,
                skippedCount = skipped,
                detectedFormat = "GSMweb CZ Bundle (23001 + 23002)",
                operatorsFound = ops,
                durationMs = System.currentTimeMillis() - start
            )
        } finally {
            _importProgress.value = BtsImportProgress()
        }
    }

    suspend fun importFromUri(
        uri: Uri,
        operatorPlmnOverride: String? = null,
        replaceOperator: Boolean = false,
        clearedOperators: MutableSet<String> = mutableSetOf(),
        nrGnbIdLenByPlmn: Map<String, Int> = emptyMap()
    ): BtsImportResult = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri) ?: "bts_import.csv"
        val resolvedPlmn = operatorPlmnOverride ?: BtsGeoUtils.inferOperatorFromFilename(displayName)
        _importProgress.value = BtsImportProgress(isImporting = true, fileName = displayName)
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Cannot open file: $displayName")
            stream.use { input ->
                val result = BtsCsvImporter.importStream(
                    inputStream = input,
                    btsDao = btsDao,
                    defaultOperatorPlmn = resolvedPlmn,
                    fileNameHint = displayName,
                    replaceOperator = replaceOperator,
                    db = db,
                    clearedOperators = clearedOperators,
                    nrGnbIdLenByPlmn = nrGnbIdLenByPlmn
                ) { processed, imported ->
                    _importProgress.value = BtsImportProgress(
                        isImporting = true,
                        fileName = displayName,
                        processedLines = processed,
                        importedCount = imported
                    )
                }
                btsDao.propagateKnownSiteCoordinates()
                attemptedGeocodeMs.clear()
                result
            }
        } finally {
            _importProgress.value = BtsImportProgress()
        }
    }

    suspend fun getDenseCellAndTacStatus(
        plmnRaw: String,
        tacRaw: String,
        ciRaw: String,
        hasMatch: Boolean,
        lat: Double,
        lon: Double
    ): BtsDensityResult = withContext(Dispatchers.IO) {
        val plmn = BtsGeoUtils.normalizeCzechOperatorPlmn(plmnRaw) ?: return@withContext BtsDensityResult()
        if (!BtsGeoUtils.isValidCzechCoord(lat, lon)) return@withContext BtsDensityResult()
        val cosLat = cos(Math.toRadians(lat)).coerceAtLeast(0.2)
        val dLat2 = 2.0 / 111.32
        val dLon2 = 2.0 / (111.32 * cosLat)
        val dense2km = btsDao.countDensePlmnCellsInBbox(
            plmn = plmn,
            minLat = lat - dLat2,
            maxLat = lat + dLat2,
            minLon = lon - dLon2,
            maxLon = lon + dLon2
        )
        val unknownInDenseDb = !hasMatch && ciRaw.isNotBlank() && dense2km >= 3

        val tac = tacRaw.toIntOrNull() ?: 0
        var tacNotInDbNear5km = false
        if (tac > 0) {
            val dLat5 = 5.0 / 111.32
            val dLon5 = 5.0 / (111.32 * cosLat)
            val dense5km = btsDao.countDensePlmnCellsInBbox(
                plmn = plmn,
                minLat = lat - dLat5,
                maxLat = lat + dLat5,
                minLon = lon - dLon5,
                maxLon = lon + dLon5
            )
            if (dense5km >= 3) {
                val tacCount5km = btsDao.countTacInBbox(
                    plmn = plmn,
                    tac = tac,
                    minLat = lat - dLat5,
                    maxLat = lat + dLat5,
                    minLon = lon - dLon5,
                    maxLon = lon + dLon5
                )
                tacNotInDbNear5km = tacCount5km == 0
            }
        }
        val distinctSites2km = btsDao.countDistinctSitesInBbox(
            minLat = lat - dLat2,
            maxLat = lat + dLat2,
            minLon = lon - dLon2,
            maxLon = lon + dLon2
        )
        BtsDensityResult(
            unknownInDenseDb = unknownInDenseDb,
            denseCellCount2km = dense2km,
            tacNotInDbNear5km = tacNotInDbNear5km,
            btsSitesWithin2km = distinctSites2km
        )
    }

    /**
     * N1: Checks BTS database coverage within 5 km of (lat, lon) for the given PLMN.
     * Cached for 30 s / 1 km to keep live evaluation cheap.
     * - NONE: 0 cells within 5 km
     * - SPARSE: 1..2 cells within 5 km
     * - OK: >= 3 cells within 5 km
     */
    suspend fun coverageAt(plmnRaw: String, lat: Double, lon: Double): BtsCoverage = withContext(Dispatchers.IO) {
        if (lat == 0.0 && lon == 0.0) return@withContext BtsCoverage.OK
        val plmn = BtsGeoUtils.normalizeCzechOperatorPlmn(plmnRaw)
            ?: plmnRaw.filter { it.isDigit() }.takeIf { it.length >= 5 }
            ?: return@withContext BtsCoverage.NONE
        val now = System.currentTimeMillis()
        val cached = coverageCache[plmn]
        if (cached != null && now - cached.atMs < 30_000L &&
            BtsGeoUtils.haversineDistanceMeters(cached.lat, cached.lon, lat, lon) < 1000.0
        ) {
            return@withContext cached.coverage
        }
        val radiusKm = 5.0
        val latDelta = radiusKm / 111.32
        val cosLat = cos(Math.toRadians(lat)).coerceAtLeast(0.2)
        val lonDelta = radiusKm / (111.32 * cosLat)
        val partner = BtsGeoUtils.mocnPartnerPlmn(plmn)
        val rows = btsDao.findNearbyWithCoords(
            centerLat = lat,
            centerLon = lon,
            minLat = lat - latDelta,
            maxLat = lat + latDelta,
            minLon = lon - lonDelta,
            maxLon = lon + lonDelta,
            limit = 40
        ).count { it.operatorPlmn == plmn || (partner != null && it.operatorPlmn == partner) }
        val cov = when {
            rows <= 0 -> BtsCoverage.NONE
            rows < 3 -> BtsCoverage.SPARSE
            else -> BtsCoverage.OK
        }
        coverageCache[plmn] = CoverageCacheEntry(lat, lon, now, cov)
        cov
    }

    fun invalidateCoverageCache() {
        coverageCache.clear()
    }

    suspend fun matchSimCell(
        sim: SimCellInfo,
        ueLat: Double,
        ueLon: Double,
        hasGnssFix: Boolean,
        isDemoMode: Boolean,
        nrGnbIdLenByPlmn: Map<String, Int> = emptyMap()
    ): BtsMatchInfo? = withContext(Dispatchers.IO) {
        if (!sim.isServing || sim.networkGen == "Searching") return@withContext null

        val plmn = BtsGeoUtils.normalizeCzechOperatorPlmn(sim.plmn)
            ?: BtsGeoUtils.normalizeCzechOperatorPlmn(sim.operatorAlpha)
            ?: return@withContext null

        val ciLong = sim.ci.toLongOrNull()?.takeIf { it > 0L }
        var matched: BtsTowerEntity? = null
        var matchType = "CI"
        var isMocn = false

        val isLte = sim.networkGen.contains("LTE", ignoreCase = true) || sim.networkGen == "5G NSA"
        if (ciLong != null) {
            matched = btsDao.findByPlmnAndCellId(plmn, ciLong)
            if (matched == null) {
                val partner = BtsGeoUtils.mocnPartnerPlmn(plmn)
                if (partner != null) {
                    matched = btsDao.findByPlmnAndCellId(partner, ciLong)
                    if (matched != null) {
                        matchType = "MOCN"
                        isMocn = true
                    }
                }
            }
            // Fallback: match co-located eNodeB tower (LTE only; supports CellMapper eNB exports & new sectors)
            if (matched == null && isLte && ciLong > 256L) {
                val enb = ciLong ushr 8
                val sameOpSiblings = btsDao.findCoLocatedByEnodeb(plmn, enb)
                if (sameOpSiblings.isNotEmpty()) {
                    matched = sameOpSiblings.firstOrNull { BtsGeoUtils.isValidCzechCoord(it.latitude, it.longitude) }
                        ?: sameOpSiblings.first()
                    matchType = "eNB"
                } else {
                    val partner = BtsGeoUtils.mocnPartnerPlmn(plmn)
                    if (partner != null) {
                        val mocnSiblings = btsDao.findCoLocatedByEnodeb(partner, enb)
                        if (mocnSiblings.isNotEmpty()) {
                            matched = mocnSiblings.firstOrNull { BtsGeoUtils.isValidCzechCoord(it.latitude, it.longitude) }
                                ?: mocnSiblings.first()
                            matchType = "MOCN eNB"
                            isMocn = true
                        }
                    }
                }
            }
        } else if (sim.pci >= 0) {
            val tacInt = sim.tac.toIntOrNull()?.takeIf { it > 0 }
            if (tacInt != null) {
                val candidates = btsDao.findByPlmnPciTac(plmn, sim.pci, tacInt)
                if (candidates.size == 1 || (candidates.isNotEmpty() && candidates.map { it.locationName }.distinct().size == 1)) {
                    matched = candidates.first()
                    matchType = "PCI+TAC"
                }
            }
        }

        val tower = matched ?: run {
            // N4: fallback to TA-multilaterated learned site position if available
            val learnedDao = db?.learnedBtsPositionDao()
            if (learnedDao != null && ciLong != null) {
                val learned = learnedDao.getPositionAnyRat(plmn, ciLong)
                if (learned != null) {
                    val hasValidUe = hasGnssFix && (ueLat != 0.0 || ueLon != 0.0)
                    val distM = if (hasValidUe) {
                        BtsGeoUtils.haversineDistanceMeters(ueLat, ueLon, learned.latitude, learned.longitude)
                    } else null
                    val azDeg = if (hasValidUe) {
                        BtsGeoUtils.bearingDegrees(ueLat, ueLon, learned.latitude, learned.longitude)
                    } else null
                    val taDeltaM = if (distM != null && sim.estimatedDistanceM != null) sim.estimatedDistanceM - distM else null
                    val freq = sim.dlFreqMhz?.takeIf { it > 0.0 } ?: BtsGeoUtils.bandToApproxFreqMhz(sim.band)
                    val fspl = BtsGeoUtils.calculateFsplDb(freq, distM)
                    return@withContext BtsMatchInfo(
                        operatorPlmn = plmn,
                        operatorName = BtsGeoUtils.operatorDisplayName(plmn),
                        cellId = ciLong,
                        enodebId = if (isLte && ciLong > 256L) ciLong ushr 8 else 0L,
                        sectorId = if (isLte && ciLong > 256L) (ciLong and 0xFF).toInt() else 0,
                        dbPci = sim.pci,
                        dbTac = sim.tac.toIntOrNull() ?: 0,
                        dbBand = sim.band,
                        locationName = "TA_LEARNED (RMS ${learned.rmsErrorM.toInt()} m)",
                        latitude = learned.latitude,
                        longitude = learned.longitude,
                        coordSource = "TA_LEARNED",
                        distanceMeters = distM,
                        azimuthDeg = azDeg,
                        taDeltaMeters = taDeltaM,
                        fsplDb = fspl,
                        matchType = "TA_LEARNED"
                    )
                }
            }
            return@withContext null
        }

        val siteTowers = when {
            tower.enodebId > 0L -> btsDao.findCoLocatedByEnodeb(tower.operatorPlmn, tower.enodebId)
            tower.locationName.isNotBlank() -> btsDao.findCoLocatedByLocation(tower.operatorPlmn, tower.locationName)
            else -> listOf(tower)
        }
        val coLocatedBands = siteTowers
            .mapNotNull { it.band.trim().takeIf { b -> b.isNotEmpty() } }
            .distinct()
            .sortedWith(compareBy { it.toIntOrNull() ?: 99999 })

        var btsLat = tower.latitude
        var btsLon = tower.longitude
        var coordSrc = tower.coordSource

        if (!BtsGeoUtils.isValidCzechCoord(btsLat, btsLon)) {
            val siblingWithCoords = siteTowers.firstOrNull { BtsGeoUtils.isValidCzechCoord(it.latitude, it.longitude) }
            if (siblingWithCoords != null) {
                btsLat = siblingWithCoords.latitude
                btsLon = siblingWithCoords.longitude
                coordSrc = siblingWithCoords.coordSource
            }
        }

        // Known VUT Brno FEKT UREL indoor site fallback during Demo Mode
        if (isDemoMode && !BtsGeoUtils.isValidCzechCoord(btsLat, btsLon) &&
            (tower.cellId == 568853L || tower.enodebId == 2222L || tower.locationName.contains("FEKT", ignoreCase = true))
        ) {
            btsLat = 49.22695
            btsLon = 16.57545
            coordSrc = "DEMO_FEKT"
        }

        val hasValidUe = hasGnssFix && (ueLat != 0.0 || ueLon != 0.0)
        val hasValidBts = BtsGeoUtils.isValidCzechCoord(btsLat, btsLon)

        val distanceMeters = if (hasValidUe && hasValidBts) {
            BtsGeoUtils.haversineDistanceMeters(ueLat, ueLon, btsLat!!, btsLon!!)
        } else null

        val azimuthDeg = if (hasValidUe && hasValidBts) {
            BtsGeoUtils.bearingDegrees(ueLat, ueLon, btsLat!!, btsLon!!)
        } else null

        val taDeltaMeters = if (distanceMeters != null && sim.estimatedDistanceM != null) {
            sim.estimatedDistanceM - distanceMeters
        } else null

        val freqMhz = sim.dlFreqMhz?.takeIf { it > 0.0 } ?: BtsGeoUtils.bandToApproxFreqMhz(tower.band)
        val fsplDb = BtsGeoUtils.calculateFsplDb(freqMhz, distanceMeters)

        val isExactSectorMatch = matchType == "CI" || matchType == "MOCN" || matchType == "PCI+TAC"
        val pciMismatch = isExactSectorMatch && sim.pci >= 0 && tower.pci >= 0 && sim.pci != tower.pci
        val simTacInt = sim.tac.toIntOrNull()
        val tacMismatch = simTacInt != null && simTacInt > 0 && tower.tac > 0 && simTacInt != tower.tac
        val fallbackSector = if (ciLong != null) {
            when {
                sim.networkGen.contains("5G SA", ignoreCase = true) -> {
                    val gnbLen = (nrGnbIdLenByPlmn[plmn] ?: 24).coerceIn(22, 32)
                    val sectorBits = 36 - gnbLen
                    (ciLong and ((1L shl sectorBits) - 1L)).toInt()
                }
                isLte -> (ciLong and 0xFF).toInt()
                else -> 0
            }
        } else tower.sectorId

        BtsMatchInfo(
            operatorPlmn = tower.operatorPlmn,
            operatorName = BtsGeoUtils.operatorDisplayName(tower.operatorPlmn),
            cellId = if (isExactSectorMatch) tower.cellId else (ciLong ?: tower.cellId),
            enodebId = tower.enodebId,
            sectorId = if (isExactSectorMatch || ciLong == null) tower.sectorId else fallbackSector,
            dbPci = if (isExactSectorMatch) tower.pci else -1,
            dbTac = tower.tac,
            dbBand = tower.band,
            gsmCid = tower.gsmCid,
            updatedDate = tower.updatedDate,
            districtCode = tower.districtCode,
            locationName = tower.locationName,
            latitude = if (hasValidBts) btsLat else null,
            longitude = if (hasValidBts) btsLon else null,
            coordSource = coordSrc,
            distanceMeters = distanceMeters,
            azimuthDeg = azimuthDeg,
            taDeltaMeters = taDeltaMeters,
            fsplDb = fsplDb,
            coLocatedBands = coLocatedBands,
            coLocatedCount = siteTowers.size.coerceAtLeast(1),
            matchType = matchType,
            isMocnShared = isMocn,
            pciMismatch = pciMismatch,
            tacMismatch = tacMismatch,
            importedAtMs = tower.importedAtMs
        )
    }

    /**
     * Resolves an unmapped serving cell via BeaconDB Wireless Geolocate API and caches it in Room DB.
     */
    suspend fun resolveUnknownCellViaBeaconDb(
        sim: SimCellInfo,
        nrGnbIdLenByPlmn: Map<String, Int> = emptyMap()
    ): BtsGeocodeResult? = withContext(Dispatchers.IO) {
        if (!sim.isServing || sim.networkGen == "Searching") return@withContext null
        val plmn = BtsGeoUtils.normalizeCzechOperatorPlmn(sim.plmn)
            ?: BtsGeoUtils.normalizeCzechOperatorPlmn(sim.operatorAlpha)
            ?: return@withContext null
        val cellId = sim.ci.toLongOrNull()?.takeIf { it > 0L } ?: return@withContext null
        val key = "beacondb:$plmn:$cellId"
        val now = System.currentTimeMillis()
        val last = attemptedGeocodeMs[key]
        if (last != null && now - last < geocodeRetryCooldownMs) return@withContext null
        attemptedGeocodeMs[key] = now

        val tac = sim.tac.toIntOrNull() ?: 0
        val res = BtsGeocoder.tryBeaconDbGeolocate(plmn, cellId, tac, sim.band) ?: return@withContext null
        val isNr = sim.networkGen.contains("5G SA", ignoreCase = true)
        val isLte = sim.networkGen.contains("LTE", ignoreCase = true) || sim.networkGen == "5G NSA"
        val (enb, sector) = when {
            isNr -> {
                val gnbLen = (nrGnbIdLenByPlmn[plmn] ?: 24).coerceIn(22, 32)
                val sectorBits = 36 - gnbLen
                (cellId ushr sectorBits) to (cellId and ((1L shl sectorBits) - 1L)).toInt()
            }
            isLte -> (if (cellId > 256L) cellId ushr 8 else 0L) to (cellId and 0xFF).toInt()
            else -> 0L to 0
        }
        val entity = BtsTowerEntity(
            operatorPlmn = plmn,
            cellId = cellId,
            enodebId = enb,
            sectorId = sector,
            pci = sim.pci,
            tac = tac,
            band = sim.band,
            locationName = "BeaconDB (${sim.networkGen} ${res.detail})".trim(),
            latitude = res.latitude,
            longitude = res.longitude,
            coordSource = res.source
        )
        btsDao.upsertPreservingCoords(plmn, listOf(entity))
        res
    }

    suspend fun geocodeSiteIfNotAttempted(
        plmn: String,
        cellId: Long,
        enodebId: Long,
        locationName: String,
        tac: Int = 0,
        band: String = ""
    ): Pair<Double, Double>? {
        if (locationName.isBlank() && cellId <= 0L) return null
        val trimmedLoc = locationName.trim()
        val locKey = if (trimmedLoc.isNotBlank()) "$plmn:loc:${trimmedLoc.lowercase(Locale.ROOT)}" else null
        val enbKey = if (enodebId > 0L) "$plmn:enb:$enodebId" else "$plmn:ci:$cellId:$trimmedLoc"
        val now = System.currentTimeMillis()
        val lastAttempt = attemptedGeocodeMs[enbKey] ?: locKey?.let { attemptedGeocodeMs[it] }
        if (lastAttempt != null && now - lastAttempt < geocodeRetryCooldownMs) {
            return null
        }
        attemptedGeocodeMs[enbKey] = now
        if (locKey != null) attemptedGeocodeMs[locKey] = now
        return geocodeAndSaveSite(plmn, cellId, enodebId, locationName, tac, band)
    }

    suspend fun geocodeAndSaveSite(
        plmn: String,
        cellId: Long,
        enodebId: Long,
        locationName: String,
        tac: Int = 0,
        band: String = ""
    ): Pair<Double, Double>? = geocodeAndSaveSiteDetailed(plmn, cellId, enodebId, locationName, tac, band)
        ?.let { it.latitude to it.longitude }

    suspend fun geocodeAndSaveSiteDetailed(
        plmn: String,
        cellId: Long,
        enodebId: Long,
        locationName: String,
        tac: Int = 0,
        band: String = "",
        searchCenterHint: Pair<Double, Double>? = null
    ): BtsGeocodeResult? = withContext(Dispatchers.IO) {
        if (locationName.isBlank() && cellId <= 0L) return@withContext null
        val res = BtsGeocoder.resolveTowerCoordinates(
            context = context,
            plmn = plmn,
            cellId = cellId,
            tac = tac,
            band = band,
            rawUmisteni = locationName,
            searchCenterHint = searchCenterHint
        ) ?: return@withContext null

        saveSiteCoordinates(
            plmn = plmn,
            cellId = cellId,
            enodebId = enodebId,
            locationName = locationName,
            lat = res.latitude,
            lon = res.longitude,
            source = res.source
        )
        res
    }

    suspend fun inferNearestDistrict(lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
        if (!BtsGeoUtils.isValidCzechCoord(lat, lon)) return@withContext null
        btsDao.findNearestDistrict(lat, lon)
    }

    suspend fun batchGeocodeDistrict(
        districtCode: String,
        plmnFilter: String? = null,
        limit: Int = 40
    ): Int = batchGeocodeSites(districtCode = districtCode, plmnFilter = plmnFilter, limit = limit).resolved

    suspend fun batchGeocodeSites(
        districtCode: String?,
        plmnFilter: String? = null,
        limit: Int = 120,
        includeCoarseUpgrade: Boolean = false,
        searchCenterHint: Pair<Double, Double>? = null
    ): BatchGeocodeSummary = withContext(Dispatchers.IO) {
        if (!isGeocodingFlag.compareAndSet(false, true)) return@withContext BatchGeocodeSummary()
        _isGeocoding.value = true
        var resolved = 0
        var propagatedCount = 0
        var ruianCount = 0
        var osmMastCount = 0
        var beaconDbCount = 0
        var fallbackCount = 0
        var attempted = 0
        val resolvedAddressCache = HashMap<String, BtsGeocodeResult>()
        try {
            propagatedCount = btsDao.propagateKnownSiteCoordinates()
            val rawPending = if (includeCoarseUpgrade) {
                btsDao.getCoarseOrUnlocatedSites(districtCode, plmnFilter, limit)
            } else if (districtCode.isNullOrBlank()) {
                btsDao.getUnlocatedSitesAll(plmnFilter, limit)
            } else {
                btsDao.getUnlocatedSitesInDistrict(districtCode, plmnFilter, limit)
            }
            val pending = if (includeCoarseUpgrade) {
                rawPending.filter { tower ->
                    // Keep valid street-level RUIAN sites (~2-10m) untouched; re-check everything coarse or unlocated
                    !(tower.coordSource.equals("RUIAN", ignoreCase = true) && BtsGeoUtils.hasStreetOrNumberHint(tower.locationName))
                }
            } else rawPending

            val effectiveAnchor: Pair<Double, Double>? = searchCenterHint ?: districtCode?.let { code ->
                btsDao.findDistrictAnchor(code)?.let { anchor ->
                    if (BtsGeoUtils.isValidCzechCoord(anchor.latitude, anchor.longitude)) {
                        anchor.latitude!! to anchor.longitude!!
                    } else null
                }
            }

            attempted = pending.size
            _geocodeProgress.value = 0 to pending.size
            pending.forEachIndexed { idx, tower ->
                val cleanAddrKey = tower.locationName.trim()
                    .takeIf { it.isNotBlank() && !it.startsWith("OpenCelliD") && !it.startsWith("CellMapper") && !it.startsWith("BeaconDB") }
                    ?.let { BtsGeoUtils.cleanLocationForGeocoding(it).lowercase(Locale.ROOT) }
                var fromCache = false
                var res = cleanAddrKey?.let { resolvedAddressCache[it] }
                if (res != null) {
                    fromCache = true
                } else if (tower.locationName.isNotBlank() && BtsGeoUtils.hasStreetOrNumberHint(tower.locationName)) {
                    val dbReuse = btsDao.findFirstLocatedByLocation(tower.locationName)
                    if (dbReuse != null && BtsGeoUtils.isValidCzechCoord(dbReuse.latitude, dbReuse.longitude)) {
                        res = BtsGeocodeResult(
                            latitude = dbReuse.latitude!!,
                            longitude = dbReuse.longitude!!,
                            source = dbReuse.coordSource.ifBlank { "RUIAN" },
                            detail = "Cached site"
                        )
                        if (cleanAddrKey != null) resolvedAddressCache[cleanAddrKey] = res
                        fromCache = true
                    }
                }
                if (res == null) {
                    res = BtsGeocoder.resolveTowerCoordinates(
                        context = context,
                        plmn = tower.operatorPlmn,
                        cellId = tower.cellId,
                        tac = tower.tac,
                        band = tower.band,
                        rawUmisteni = tower.locationName,
                        searchCenterHint = effectiveAnchor
                    )
                    if (res != null && cleanAddrKey != null && BtsGeoUtils.hasStreetOrNumberHint(tower.locationName)) {
                        resolvedAddressCache[cleanAddrKey] = res
                    }
                }
                if (res != null) {
                    val prevHas = BtsGeoUtils.isValidCzechCoord(tower.latitude, tower.longitude)
                    val isLegacyUnstreetedRuian = tower.coordSource.equals("RUIAN", ignoreCase = true) &&
                        !BtsGeoUtils.hasStreetOrNumberHint(tower.locationName)
                    val oldPrio = BtsGeoUtils.coordSourcePriority(tower.coordSource)
                    val newPrio = BtsGeoUtils.coordSourcePriority(res.source)
                    val shouldWrite = !prevHas ||
                        newPrio > oldPrio ||
                        (includeCoarseUpgrade && newPrio >= oldPrio) ||
                        (isLegacyUnstreetedRuian && res.source in setOf("OSM_MAST", "BEACONDB"))

                    if (shouldWrite) {
                        saveSiteCoordinates(
                            plmn = tower.operatorPlmn,
                            cellId = tower.cellId,
                            enodebId = tower.enodebId,
                            locationName = tower.locationName,
                            lat = res.latitude,
                            lon = res.longitude,
                            source = res.source,
                            applyToEntireSite = true,
                            shareWithMocnPartner = false
                        )
                        resolved++
                        when (res.source) {
                            "RUIAN" -> ruianCount++
                            "OSM_MAST" -> osmMastCount++
                            "BEACONDB" -> beaconDbCount++
                            else -> fallbackCount++
                        }
                    }
                }
                _geocodeProgress.value = (idx + 1) to pending.size
                if (!fromCache) delay(150L)
            }
            BatchGeocodeSummary(
                attempted = attempted,
                resolved = resolved,
                propagatedCount = propagatedCount,
                ruianCount = ruianCount,
                osmMastCount = osmMastCount,
                beaconDbCount = beaconDbCount,
                fallbackCount = fallbackCount
            )
        } finally {
            _isGeocoding.value = false
            isGeocodingFlag.set(false)
            _geocodeProgress.value = 0 to 0
        }
    }

    suspend fun saveSiteCoordinates(
        plmn: String,
        cellId: Long,
        enodebId: Long,
        locationName: String,
        lat: Double,
        lon: Double,
        source: String = "MANUAL",
        applyToEntireSite: Boolean = true,
        shareWithMocnPartner: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val partner = if (shareWithMocnPartner) BtsGeoUtils.mocnPartnerPlmn(plmn) else null
        btsDao.saveSiteCoordinates(
            plmn = plmn,
            cellId = cellId,
            enodebId = enodebId,
            locationName = locationName,
            lat = lat,
            lon = lon,
            source = source,
            applyToEntireSite = applyToEntireSite,
            mocnPartnerPlmn = partner
        )
    }

    suspend fun findNearbyTowers(
        lat: Double,
        lon: Double,
        radiusKm: Double = 6.0,
        limit: Int = 220
    ): List<BtsTowerEntity> = withContext(Dispatchers.IO) {
        if (!BtsGeoUtils.isValidCzechCoord(lat, lon)) return@withContext emptyList()
        val latDelta = radiusKm / 111.32
        val cosLat = cos(Math.toRadians(lat)).coerceAtLeast(0.2)
        val lonDelta = radiusKm / (111.32 * cosLat)
        btsDao.findNearbyWithCoords(
            centerLat = lat,
            centerLon = lon,
            minLat = lat - latDelta,
            maxLat = lat + latDelta,
            minLon = lon - lonDelta,
            maxLon = lon + lonDelta,
            limit = limit
        )
    }

    suspend fun searchTowers(query: String, plmnFilter: String? = null, limit: Int = 120): List<BtsTowerEntity> =
        withContext(Dispatchers.IO) {
            btsDao.searchTowers(query.trim(), plmnFilter, limit)
        }

    suspend fun getSiteCells(plmn: String, enodebId: Long, cellId: Long): List<BtsTowerEntity> =
        withContext(Dispatchers.IO) {
            btsDao.findSiteCells(plmn, enodebId, cellId)
        }

    suspend fun deleteOperator(plmn: String) = withContext(Dispatchers.IO) {
        btsDao.deleteByOperator(plmn)
        attemptedGeocodeMs.clear()
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        btsDao.deleteAll()
        attemptedGeocodeMs.clear()
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }
}
