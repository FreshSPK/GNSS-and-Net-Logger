package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.bts.BtsGeoUtils
import kotlinx.coroutines.flow.Flow

data class OperatorBtsStats(
    val operatorPlmn: String,
    val totalCount: Int,
    val locatedCount: Int
)

data class ExistingCoordRow(
    val cellId: Long,
    val pci: Int,
    val tac: Int,
    val band: String,
    val gsmCid: String,
    val updatedDate: String,
    val districtCode: String,
    val locationName: String,
    val latitude: Double?,
    val longitude: Double?,
    val coordSource: String
)

data class EnodebCoordCandidate(
    val operatorPlmn: String,
    val enodebId: Long,
    val latitude: Double,
    val longitude: Double,
    val coordSource: String
)

data class LocationCoordCandidate(
    val operatorPlmn: String,
    val locationName: String,
    val latitude: Double,
    val longitude: Double,
    val coordSource: String
)

@Dao
interface BtsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBatch(towers: List<BtsTowerEntity>)

    @Query(
        "SELECT cellId, pci, tac, band, gsmCid, updatedDate, districtCode, locationName, latitude, longitude, coordSource " +
            "FROM bts_towers WHERE operatorPlmn = :plmn AND cellId IN (:cellIds)"
    )
    suspend fun getExistingMetaForBatch(plmn: String, cellIds: List<Long>): List<ExistingCoordRow>

    @Transaction
    suspend fun upsertPreservingCoords(plmn: String, towers: List<BtsTowerEntity>) {
        if (towers.isEmpty()) return
        val ids = towers.map { it.cellId }
        val existingMap = mutableMapOf<Long, ExistingCoordRow>()
        for (chunk in ids.chunked(450)) {
            getExistingMetaForBatch(plmn, chunk).forEach { row ->
                existingMap[row.cellId] = row
            }
        }
        val merged = mutableListOf<BtsTowerEntity>()
        for (item in towers) {
            val prev = existingMap[item.cellId]
            val mergedItem = if (prev == null) {
                item
            } else {
                val itemHasCoords = BtsGeoUtils.isValidCzechCoord(item.latitude, item.longitude)
                val prevHasCoords = BtsGeoUtils.isValidCzechCoord(prev.latitude, prev.longitude)
                val useNewCoords = when {
                    !itemHasCoords -> false
                    !prevHasCoords -> true
                    else -> BtsGeoUtils.coordSourcePriority(item.coordSource) >= BtsGeoUtils.coordSourcePriority(prev.coordSource)
                }
                val lat = if (useNewCoords) item.latitude else prev.latitude
                val lon = if (useNewCoords) item.longitude else prev.longitude
                val coordSrc = if (useNewCoords) item.coordSource else prev.coordSource

                val isItemLocSynthetic = item.locationName.isBlank() ||
                    item.locationName.startsWith("OpenCelliD") ||
                    item.locationName.startsWith("CellMapper") ||
                    item.locationName.startsWith("BeaconDB")
                val isPrevLocRich = prev.locationName.isNotBlank() &&
                    !prev.locationName.startsWith("OpenCelliD") &&
                    !prev.locationName.startsWith("CellMapper") &&
                    !prev.locationName.startsWith("BeaconDB")
                val mergedLocation = when {
                    isItemLocSynthetic && isPrevLocRich -> prev.locationName
                    item.locationName.isBlank() -> prev.locationName
                    else -> item.locationName
                }

                val isItemBandNumeric = item.band.isNotEmpty() && item.band.all { it.isDigit() }
                val isPrevBandNumeric = prev.band.isNotEmpty() && prev.band.all { it.isDigit() }
                val mergedBand = when {
                    !isItemBandNumeric && isPrevBandNumeric -> prev.band
                    item.band.isBlank() -> prev.band
                    else -> item.band
                }

                val isCoarsePciZero = item.pci == 0 && (
                    item.coordSource.equals("OPENCELLID", ignoreCase = true) ||
                        item.coordSource.equals("BEACONDB", ignoreCase = true) ||
                        item.locationName.startsWith("OpenCelliD") ||
                        item.locationName.startsWith("BeaconDB")
                    )
                val mergedPci = when {
                    item.pci > 0 -> item.pci
                    item.pci == 0 && !isCoarsePciZero -> 0
                    item.pci == 0 && prev.pci < 0 -> 0
                    else -> prev.pci
                }

                item.copy(
                    pci = mergedPci,
                    tac = if (item.tac > 0) item.tac else prev.tac,
                    band = mergedBand,
                    gsmCid = item.gsmCid.ifBlank { prev.gsmCid },
                    updatedDate = item.updatedDate.ifBlank { prev.updatedDate },
                    districtCode = item.districtCode.ifBlank { prev.districtCode },
                    locationName = mergedLocation,
                    latitude = lat,
                    longitude = lon,
                    coordSource = coordSrc
                )
            }
            existingMap[mergedItem.cellId] = ExistingCoordRow(
                cellId = mergedItem.cellId,
                pci = mergedItem.pci,
                tac = mergedItem.tac,
                band = mergedItem.band,
                gsmCid = mergedItem.gsmCid,
                updatedDate = mergedItem.updatedDate,
                districtCode = mergedItem.districtCode,
                locationName = mergedItem.locationName,
                latitude = mergedItem.latitude,
                longitude = mergedItem.longitude,
                coordSource = mergedItem.coordSource
            )
            merged.add(mergedItem)
        }
        val deduplicated = merged.associateBy { it.cellId }.values.toList()
        upsertBatch(deduplicated)
    }

    @Query("SELECT * FROM bts_towers WHERE operatorPlmn = :plmn AND enodebId IN (:enodebIds)")
    suspend fun findCoLocatedByEnodebBatch(plmn: String, enodebIds: List<Long>): List<BtsTowerEntity>

    /**
     * Applies eNodeB/gNodeB-level tower coordinates (e.g. from CellMapper eNB CSV exports).
     * Updates existing co-located cells only if the incoming source has higher/equal precision,
     * or inserts a site-anchor entry when no cells for that eNodeB exist yet.
     */
    @Transaction
    suspend fun applyEnodebTowersPreservingPriority(plmn: String, anchors: List<BtsTowerEntity>) {
        if (anchors.isEmpty()) return
        val validAnchors = anchors.filter { it.enodebId > 0L }
        if (validAnchors.isEmpty()) return
        val existingByEnb = mutableMapOf<Long, MutableList<BtsTowerEntity>>()
        for (chunk in validAnchors.map { it.enodebId }.distinct().chunked(450)) {
            findCoLocatedByEnodebBatch(plmn, chunk).forEach { row ->
                existingByEnb.getOrPut(row.enodebId) { mutableListOf() }.add(row)
            }
        }
        val toInsert = LinkedHashMap<Long, BtsTowerEntity>()
        for (anchor in validAnchors) {
            val existing = existingByEnb[anchor.enodebId]
            if (existing.isNullOrEmpty()) {
                toInsert[anchor.cellId] = anchor
            } else {
                val newPrio = BtsGeoUtils.coordSourcePriority(anchor.coordSource)
                for (row in existing) {
                    val prevHas = BtsGeoUtils.isValidCzechCoord(row.latitude, row.longitude)
                    val prevPrio = BtsGeoUtils.coordSourcePriority(row.coordSource)
                    if (!prevHas || newPrio >= prevPrio) {
                        toInsert[row.cellId] = row.copy(
                            latitude = anchor.latitude,
                            longitude = anchor.longitude,
                            coordSource = anchor.coordSource,
                            locationName = if (row.locationName.isBlank()) anchor.locationName else row.locationName,
                            band = if (row.band.isBlank()) anchor.band else row.band,
                            tac = if (row.tac <= 0 && anchor.tac > 0) anchor.tac else row.tac
                        )
                    }
                }
            }
        }
        if (toInsert.isNotEmpty()) {
            upsertBatch(toInsert.values.toList())
        }
    }

    @Query("SELECT * FROM bts_towers WHERE operatorPlmn = :plmn AND cellId = :cellId LIMIT 1")
    suspend fun findByPlmnAndCellId(plmn: String, cellId: Long): BtsTowerEntity?

    @Query("SELECT * FROM bts_towers WHERE cellId = :cellId")
    suspend fun findByCellId(cellId: Long): List<BtsTowerEntity>

    @Query("SELECT * FROM bts_towers WHERE operatorPlmn = :plmn AND pci = :pci AND tac = :tac LIMIT 10")
    suspend fun findByPlmnPciTac(plmn: String, pci: Int, tac: Int): List<BtsTowerEntity>

    @Query("SELECT * FROM bts_towers WHERE operatorPlmn = :plmn AND enodebId = :enodebId ORDER BY band, sectorId")
    suspend fun findCoLocatedByEnodeb(plmn: String, enodebId: Long): List<BtsTowerEntity>

    @Query("SELECT * FROM bts_towers WHERE operatorPlmn = :plmn AND locationName = :locationName AND locationName != '' ORDER BY band, sectorId")
    suspend fun findCoLocatedByLocation(plmn: String, locationName: String): List<BtsTowerEntity>

    @Query(
        "SELECT * FROM bts_towers WHERE operatorPlmn = :plmn " +
            "AND ((:enodebId > 0 AND enodebId = :enodebId) OR cellId = :cellId) " +
            "ORDER BY band, sectorId"
    )
    suspend fun findSiteCells(plmn: String, enodebId: Long, cellId: Long): List<BtsTowerEntity>

    @Query(
        "SELECT * FROM bts_towers " +
            "WHERE latitude IS NOT NULL AND longitude IS NOT NULL " +
            "AND latitude BETWEEN :minLat AND :maxLat " +
            "AND longitude BETWEEN :minLon AND :maxLon " +
            "GROUP BY operatorPlmn, CASE WHEN enodebId > 0 THEN enodebId ELSE cellId END " +
            "ORDER BY ((latitude - :centerLat) * (latitude - :centerLat) + 0.42 * (longitude - :centerLon) * (longitude - :centerLon)) ASC " +
            "LIMIT :limit"
    )
    suspend fun findNearbyWithCoords(
        centerLat: Double,
        centerLon: Double,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        limit: Int = 220
    ): List<BtsTowerEntity>

    @Query(
        "SELECT operatorPlmn, COUNT(*) AS totalCount, " +
            "SUM(CASE WHEN latitude IS NOT NULL AND longitude IS NOT NULL THEN 1 ELSE 0 END) AS locatedCount " +
            "FROM bts_towers GROUP BY operatorPlmn"
    )
    fun observeOperatorStats(): Flow<List<OperatorBtsStats>>

    @Query("SELECT COUNT(*) FROM bts_towers")
    suspend fun getTotalCount(): Int

    @Query("SELECT DISTINCT districtCode FROM bts_towers WHERE districtCode != '' ORDER BY districtCode")
    fun observeDistrictCodes(): Flow<List<String>>

    @Query(
        "SELECT * FROM bts_towers " +
            "WHERE (:plmn IS NULL OR operatorPlmn = :plmn) " +
            "AND (:query = '' OR locationName LIKE '%' || :query || '%' " +
            "OR districtCode LIKE '%' || :query || '%' " +
            "OR coordSource LIKE '%' || :query || '%') " +
            "ORDER BY CASE WHEN latitude IS NOT NULL THEN 0 ELSE 1 END, cellId ASC " +
            "LIMIT :limit"
    )
    suspend fun searchTowersText(query: String, plmn: String?, limit: Int = 120): List<BtsTowerEntity>

    @Query(
        "SELECT * FROM bts_towers " +
            "WHERE (:plmn IS NULL OR operatorPlmn = :plmn) " +
            "AND (cellId = :num OR enodebId = :num OR pci = :num) " +
            "ORDER BY CASE WHEN latitude IS NOT NULL THEN 0 ELSE 1 END, cellId ASC " +
            "LIMIT :limit"
    )
    suspend fun searchTowersNumeric(num: Long, plmn: String?, limit: Int = 120): List<BtsTowerEntity>

    suspend fun searchTowers(query: String, plmn: String?, limit: Int = 120): List<BtsTowerEntity> {
        val trimmed = query.trim()
        val numeric = trimmed.toLongOrNull()
        return if (numeric != null) {
            searchTowersNumeric(numeric, plmn, limit)
        } else {
            searchTowersText(trimmed, plmn, limit)
        }
    }

    @Query(
        "SELECT COUNT(*) FROM bts_towers " +
            "WHERE operatorPlmn = :plmn " +
            "AND UPPER(coordSource) != 'BEACONDB' " +
            "AND latitude IS NOT NULL AND longitude IS NOT NULL " +
            "AND latitude BETWEEN :minLat AND :maxLat " +
            "AND longitude BETWEEN :minLon AND :maxLon"
    )
    suspend fun countDensePlmnCellsInBbox(
        plmn: String,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double
    ): Int

    @Query(
        "SELECT COUNT(*) FROM bts_towers " +
            "WHERE operatorPlmn = :plmn AND tac = :tac " +
            "AND UPPER(coordSource) != 'BEACONDB' " +
            "AND latitude IS NOT NULL AND longitude IS NOT NULL " +
            "AND latitude BETWEEN :minLat AND :maxLat " +
            "AND longitude BETWEEN :minLon AND :maxLon"
    )
    suspend fun countTacInBbox(
        plmn: String,
        tac: Int,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double
    ): Int

    @Query(
        "SELECT COUNT(*) FROM bts_towers " +
            "WHERE operatorPlmn = :plmn " +
            "AND UPPER(coordSource) != 'BEACONDB' " +
            "AND latitude IS NOT NULL AND longitude IS NOT NULL"
    )
    suspend fun countLocatedNonBeaconByPlmn(plmn: String): Int

    @Query(
        "SELECT COUNT(DISTINCT operatorPlmn || '|' || CASE WHEN enodebId > 0 THEN CAST(enodebId AS TEXT) ELSE CAST(cellId AS TEXT) END) " +
            "FROM bts_towers " +
            "WHERE latitude IS NOT NULL AND longitude IS NOT NULL " +
            "AND latitude BETWEEN :minLat AND :maxLat " +
            "AND longitude BETWEEN :minLon AND :maxLon"
    )
    suspend fun countDistinctSitesInBbox(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double
    ): Int

    @Query(
        "SELECT * FROM bts_towers " +
            "WHERE districtCode = :districtCode " +
            "AND (:plmn IS NULL OR operatorPlmn = :plmn) " +
            "AND (latitude IS NULL OR longitude IS NULL) " +
            "GROUP BY CASE " +
            "WHEN locationName != '' AND locationName NOT LIKE 'OpenCelliD%' AND locationName NOT LIKE 'CellMapper%' AND locationName NOT LIKE 'BeaconDB%' " +
            "THEN 'LOC:' || operatorPlmn || '|' || locationName " +
            "WHEN enodebId > 0 THEN 'ENB:' || operatorPlmn || '|' || CAST(enodebId AS TEXT) " +
            "ELSE 'CI:' || operatorPlmn || '|' || CAST(cellId AS TEXT) END " +
            "LIMIT :limit"
    )
    suspend fun getUnlocatedSitesInDistrict(
        districtCode: String,
        plmn: String?,
        limit: Int = 50
    ): List<BtsTowerEntity>

    @Query(
        "SELECT * FROM bts_towers " +
            "WHERE (:plmn IS NULL OR operatorPlmn = :plmn) " +
            "AND (latitude IS NULL OR longitude IS NULL) " +
            "GROUP BY CASE " +
            "WHEN locationName != '' AND locationName NOT LIKE 'OpenCelliD%' AND locationName NOT LIKE 'CellMapper%' AND locationName NOT LIKE 'BeaconDB%' " +
            "THEN 'LOC:' || operatorPlmn || '|' || locationName " +
            "WHEN enodebId > 0 THEN 'ENB:' || operatorPlmn || '|' || CAST(enodebId AS TEXT) " +
            "ELSE 'CI:' || operatorPlmn || '|' || CAST(cellId AS TEXT) END " +
            "LIMIT :limit"
    )
    suspend fun getUnlocatedSitesAll(
        plmn: String?,
        limit: Int = 50
    ): List<BtsTowerEntity>

    @Query(
        "SELECT * FROM bts_towers " +
            "WHERE (:districtCode IS NULL OR districtCode = :districtCode) " +
            "AND (:plmn IS NULL OR operatorPlmn = :plmn) " +
            "AND ((latitude IS NULL OR longitude IS NULL) " +
            "OR UPPER(coordSource) IN ('GEOCODER', 'NOMINATIM', 'BEACONDB', 'OPENCELLID', 'CELLMAPPER_LOG', 'RUIAN')) " +
            "GROUP BY CASE " +
            "WHEN locationName != '' AND locationName NOT LIKE 'OpenCelliD%' AND locationName NOT LIKE 'CellMapper%' AND locationName NOT LIKE 'BeaconDB%' " +
            "THEN 'LOC:' || operatorPlmn || '|' || locationName " +
            "WHEN enodebId > 0 THEN 'ENB:' || operatorPlmn || '|' || CAST(enodebId AS TEXT) " +
            "ELSE 'CI:' || operatorPlmn || '|' || CAST(cellId AS TEXT) END " +
            "ORDER BY CASE WHEN latitude IS NULL OR longitude IS NULL THEN 0 " +
            "WHEN UPPER(coordSource) IN ('GEOCODER', 'NOMINATIM', 'CELLMAPPER_LOG') THEN 1 " +
            "WHEN UPPER(coordSource) IN ('BEACONDB', 'OPENCELLID') THEN 2 ELSE 3 END, cellId ASC " +
            "LIMIT :limit"
    )
    suspend fun getCoarseOrUnlocatedSites(
        districtCode: String?,
        plmn: String?,
        limit: Int = 120
    ): List<BtsTowerEntity>

    @Query(
        "SELECT * FROM bts_towers " +
            "WHERE districtCode = :districtCode AND latitude IS NOT NULL AND longitude IS NOT NULL " +
            "ORDER BY CASE WHEN UPPER(coordSource) IN ('MANUAL','CLF','NTM','KML','GPX','GEOJSON','RUIAN','OSM_MAST') THEN 0 ELSE 1 END " +
            "LIMIT 1"
    )
    suspend fun findDistrictAnchor(districtCode: String): BtsTowerEntity?

    @Query(
        "SELECT districtCode FROM bts_towers " +
            "WHERE districtCode != '' AND latitude IS NOT NULL AND longitude IS NOT NULL " +
            "ORDER BY ((latitude - :lat) * (latitude - :lat) + 0.42 * (longitude - :lon) * (longitude - :lon)) ASC " +
            "LIMIT 1"
    )
    suspend fun findNearestDistrict(lat: Double, lon: Double): String?

    @Query(
        "SELECT * FROM bts_towers " +
            "WHERE locationName = :locationName " +
            "AND locationName != '' " +
            "AND locationName NOT LIKE 'OpenCelliD%' " +
            "AND locationName NOT LIKE 'CellMapper%' " +
            "AND locationName NOT LIKE 'BeaconDB%' " +
            "AND latitude IS NOT NULL AND longitude IS NOT NULL " +
            "LIMIT 1"
    )
    suspend fun findFirstLocatedByLocation(locationName: String): BtsTowerEntity?

    @Query(
        "SELECT t.operatorPlmn, t.enodebId, t.latitude, t.longitude, t.coordSource " +
            "FROM bts_towers t " +
            "WHERE t.enodebId > 0 AND t.latitude IS NOT NULL AND t.longitude IS NOT NULL " +
            "AND t.cellId = (" +
            "SELECT t2.cellId FROM bts_towers t2 " +
            "WHERE t2.operatorPlmn = t.operatorPlmn " +
            "AND t2.enodebId = t.enodebId " +
            "AND t2.latitude IS NOT NULL AND t2.longitude IS NOT NULL " +
            "ORDER BY CASE UPPER(t2.coordSource) " +
            "WHEN 'MANUAL' THEN 100 " +
            "WHEN 'CLF' THEN 85 WHEN 'NTM' THEN 85 WHEN 'KML' THEN 85 WHEN 'GPX' THEN 85 WHEN 'GEOJSON' THEN 85 WHEN 'IMPORT' THEN 85 WHEN 'DEMO_FEKT' THEN 85 " +
            "WHEN 'RUIAN' THEN 80 " +
            "WHEN 'OSM_MAST' THEN 75 " +
            "WHEN 'CELLMAPPER' THEN 70 " +
            "WHEN 'GEOCODER' THEN 55 WHEN 'NOMINATIM' THEN 55 " +
            "WHEN 'BEACONDB' THEN 45 " +
            "WHEN 'OPENCELLID' THEN 40 " +
            "WHEN 'CELLMAPPER_LOG' THEN 25 " +
            "ELSE 0 END DESC, t2.cellId ASC " +
            "LIMIT 1" +
            ") " +
            "AND EXISTS (" +
            "SELECT 1 FROM bts_towers missing " +
            "WHERE missing.operatorPlmn = t.operatorPlmn " +
            "AND missing.enodebId = t.enodebId " +
            "AND (missing.latitude IS NULL OR missing.longitude IS NULL)" +
            ")"
    )
    suspend fun findEnodebPropagationCandidates(): List<EnodebCoordCandidate>

    @Query(
        "SELECT t.operatorPlmn, t.locationName, t.latitude, t.longitude, t.coordSource " +
            "FROM bts_towers t " +
            "WHERE t.locationName != '' " +
            "AND t.locationName NOT LIKE 'OpenCelliD%' " +
            "AND t.locationName NOT LIKE 'CellMapper%' " +
            "AND t.locationName NOT LIKE 'BeaconDB%' " +
            "AND t.latitude IS NOT NULL AND t.longitude IS NOT NULL " +
            "AND t.cellId = (" +
            "SELECT t2.cellId FROM bts_towers t2 " +
            "WHERE t2.operatorPlmn = t.operatorPlmn " +
            "AND t2.locationName = t.locationName " +
            "AND t2.latitude IS NOT NULL AND t2.longitude IS NOT NULL " +
            "ORDER BY CASE UPPER(t2.coordSource) " +
            "WHEN 'MANUAL' THEN 100 " +
            "WHEN 'CLF' THEN 85 WHEN 'NTM' THEN 85 WHEN 'KML' THEN 85 WHEN 'GPX' THEN 85 WHEN 'GEOJSON' THEN 85 WHEN 'IMPORT' THEN 85 WHEN 'DEMO_FEKT' THEN 85 " +
            "WHEN 'RUIAN' THEN 80 " +
            "WHEN 'OSM_MAST' THEN 75 " +
            "WHEN 'CELLMAPPER' THEN 70 " +
            "WHEN 'GEOCODER' THEN 55 WHEN 'NOMINATIM' THEN 55 " +
            "WHEN 'BEACONDB' THEN 45 " +
            "WHEN 'OPENCELLID' THEN 40 " +
            "WHEN 'CELLMAPPER_LOG' THEN 25 " +
            "ELSE 0 END DESC, t2.cellId ASC " +
            "LIMIT 1" +
            ") " +
            "AND EXISTS (" +
            "SELECT 1 FROM bts_towers missing " +
            "WHERE missing.operatorPlmn = t.operatorPlmn " +
            "AND missing.locationName = t.locationName " +
            "AND (missing.latitude IS NULL OR missing.longitude IS NULL)" +
            ")"
    )
    suspend fun findLocationPropagationCandidates(): List<LocationCoordCandidate>

    @Query(
        "UPDATE bts_towers SET latitude = :lat, longitude = :lon, coordSource = :source " +
            "WHERE operatorPlmn = :plmn AND cellId = :cellId"
    )
    suspend fun updateTowerCoordinates(plmn: String, cellId: Long, lat: Double, lon: Double, source: String)

    @Query(
        "UPDATE bts_towers SET latitude = :lat, longitude = :lon, coordSource = :source " +
            "WHERE operatorPlmn = :plmn AND enodebId = :enodebId AND enodebId > 0"
    )
    suspend fun updateSiteCoordinatesByEnodeb(plmn: String, enodebId: Long, lat: Double, lon: Double, source: String): Int

    @Query(
        "UPDATE bts_towers SET latitude = :lat, longitude = :lon, coordSource = :source " +
            "WHERE operatorPlmn = :plmn AND enodebId = :enodebId AND enodebId > 0 " +
            "AND (latitude IS NULL OR longitude IS NULL)"
    )
    suspend fun updateMissingSiteCoordinatesByEnodeb(plmn: String, enodebId: Long, lat: Double, lon: Double, source: String): Int

    @Query(
        "UPDATE bts_towers SET latitude = :lat, longitude = :lon, coordSource = :source " +
            "WHERE operatorPlmn = :plmn AND locationName = :locationName AND locationName != ''"
    )
    suspend fun updateSiteCoordinatesByLocation(plmn: String, locationName: String, lat: Double, lon: Double, source: String): Int

    @Query(
        "UPDATE bts_towers SET latitude = :lat, longitude = :lon, coordSource = :source " +
            "WHERE operatorPlmn = :plmn AND locationName = :locationName AND locationName != '' " +
            "AND (latitude IS NULL OR longitude IS NULL)"
    )
    suspend fun updateMissingSiteCoordinatesByLocation(plmn: String, locationName: String, lat: Double, lon: Double, source: String): Int

    @Transaction
    suspend fun propagateKnownSiteCoordinates(): Int {
        var totalUpdated = 0
        for (c in findEnodebPropagationCandidates()) {
            totalUpdated += updateMissingSiteCoordinatesByEnodeb(
                plmn = c.operatorPlmn,
                enodebId = c.enodebId,
                lat = c.latitude,
                lon = c.longitude,
                source = c.coordSource
            )
        }
        for (c in findLocationPropagationCandidates()) {
            totalUpdated += updateMissingSiteCoordinatesByLocation(
                plmn = c.operatorPlmn,
                locationName = c.locationName,
                lat = c.latitude,
                lon = c.longitude,
                source = c.coordSource
            )
        }
        return totalUpdated
    }

    fun shouldUpgradeRow(
        existing: BtsTowerEntity,
        incomingSource: String,
        allowSamePriority: Boolean = false
    ): Boolean {
        val prevHas = BtsGeoUtils.isValidCzechCoord(existing.latitude, existing.longitude)
        val prevSrc = existing.coordSource.uppercase(java.util.Locale.ROOT)
        val newSrc = incomingSource.uppercase(java.util.Locale.ROOT)
        if (prevSrc == "MANUAL" && newSrc != "MANUAL") return false
        if (!prevHas) return true
        val isLegacyUnstreetedRuian = prevSrc == "RUIAN" && !BtsGeoUtils.hasStreetOrNumberHint(existing.locationName)
        if (isLegacyUnstreetedRuian && newSrc in setOf("OSM_MAST", "BEACONDB")) return true
        val prevPrio = BtsGeoUtils.coordSourcePriority(prevSrc)
        val newPrio = BtsGeoUtils.coordSourcePriority(newSrc)
        return if (allowSamePriority) newPrio >= prevPrio else newPrio > prevPrio
    }

    @Transaction
    suspend fun saveSiteCoordinates(
        plmn: String,
        cellId: Long,
        enodebId: Long,
        locationName: String,
        lat: Double,
        lon: Double,
        source: String,
        applyToEntireSite: Boolean = true,
        mocnPartnerPlmn: String? = null
    ) {
        val isManual = source.equals("MANUAL", ignoreCase = true)
        val updatedRows = LinkedHashMap<Pair<String, Long>, BtsTowerEntity>()

        findByPlmnAndCellId(plmn, cellId)?.let { row ->
            if (isManual || shouldUpgradeRow(row, source, allowSamePriority = true)) {
                updatedRows[row.operatorPlmn to row.cellId] = row.copy(latitude = lat, longitude = lon, coordSource = source)
            }
        }
        val hasValidLocName = locationName.isNotBlank() &&
            !locationName.startsWith("OpenCelliD") &&
            !locationName.startsWith("CellMapper") &&
            !locationName.startsWith("BeaconDB")

        if (applyToEntireSite) {
            if (enodebId > 0L) {
                findCoLocatedByEnodeb(plmn, enodebId).forEach { row ->
                    if (isManual || shouldUpgradeRow(row, source, allowSamePriority = true)) {
                        updatedRows[row.operatorPlmn to row.cellId] = row.copy(latitude = lat, longitude = lon, coordSource = source)
                    }
                }
            }
            if (hasValidLocName) {
                findCoLocatedByLocation(plmn, locationName).forEach { row ->
                    if (isManual || shouldUpgradeRow(row, source, allowSamePriority = true)) {
                        updatedRows[row.operatorPlmn to row.cellId] = row.copy(latitude = lat, longitude = lon, coordSource = source)
                    }
                }
            }
        }
        if (mocnPartnerPlmn != null) {
            if (enodebId > 0L) {
                findCoLocatedByEnodeb(mocnPartnerPlmn, enodebId).forEach { partnerRow ->
                    if (!partnerRow.coordSource.equals("MANUAL", ignoreCase = true) &&
                        shouldUpgradeRow(partnerRow, source, allowSamePriority = isManual)
                    ) {
                        updatedRows[partnerRow.operatorPlmn to partnerRow.cellId] =
                            partnerRow.copy(latitude = lat, longitude = lon, coordSource = source)
                    }
                }
            }
            if (hasValidLocName) {
                findCoLocatedByLocation(mocnPartnerPlmn, locationName).forEach { partnerRow ->
                    if (!partnerRow.coordSource.equals("MANUAL", ignoreCase = true) &&
                        shouldUpgradeRow(partnerRow, source, allowSamePriority = isManual)
                    ) {
                        updatedRows[partnerRow.operatorPlmn to partnerRow.cellId] =
                            partnerRow.copy(latitude = lat, longitude = lon, coordSource = source)
                    }
                }
            }
        }
        if (updatedRows.isNotEmpty()) {
            upsertBatch(updatedRows.values.toList())
        }
    }

    @Query("DELETE FROM bts_towers WHERE operatorPlmn = :plmn")
    suspend fun deleteByOperator(plmn: String)

    @Query("DELETE FROM bts_towers")
    suspend fun deleteAll()
}
