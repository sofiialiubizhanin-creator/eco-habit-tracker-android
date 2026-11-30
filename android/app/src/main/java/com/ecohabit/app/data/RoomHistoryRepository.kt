package com.ecohabit.app.data

import com.ecohabit.app.data.local.HistoryDao
import com.ecohabit.app.data.local.HistoryEntity
import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.HistoryRecord
import com.ecohabit.app.domain.HistoryRepository
import com.ecohabit.app.domain.RecordStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Phase 4 Advanced, step 1: the table can now hold WAITING rows (no result yet). They are created and shown
// from steps 2–3; until then toDomain() returns null for them and they are skipped.

/** [HistoryRepository] backed by the Room database. Converts between table rows and domain records. */
class RoomHistoryRepository(private val dao: HistoryDao) : HistoryRepository {

    override suspend fun add(inputText: String, distanceKm: Double?, analysis: EcoAnalysis, receivedAt: Long): Long =
        dao.insert(newEntity(inputText, distanceKm, analysis, receivedAt))

    override fun observeAll(): Flow<List<HistoryRecord>> =
        dao.observeAll().map { rows -> rows.mapNotNull { it.toDomain() } }

    override suspend fun get(id: Long): HistoryRecord? = dao.getById(id)?.toDomain()

    override suspend fun delete(id: Long): Boolean = dao.deleteById(id) > 0

    override suspend fun clear() {
        dao.deleteAll()
    }
}

/** A new row for a successful result. Only these fields are stored (no errors, keys or device data). */
internal fun newEntity(inputText: String, distanceKm: Double?, analysis: EcoAnalysis, receivedAt: Long) =
    HistoryEntity(
        createdAt = receivedAt,
        inputText = inputText,
        distanceKm = distanceKm,
        category = analysis.category.apiValue,
        isEcoAction = analysis.isEcoAction,
        co2SavedKg = analysis.co2SavedKg,
        tip = analysis.tip,
        processingTimeMs = analysis.processingTimeMs,
        status = RecordStatus.COMPLETE.name,
        completedAt = receivedAt,
    )

/**
 * Row -> domain. Values were validated before saving; unknown ones fall back safely instead of crashing.
 * Returns null for a row without a result (a WAITING request).
 */
internal fun HistoryEntity.toDomain(): HistoryRecord? {
    if (category == null || isEcoAction == null || co2SavedKg == null || tip == null || processingTimeMs == null) {
        return null
    }
    return HistoryRecord(
        id = id,
        receivedAt = completedAt ?: createdAt,
        inputText = inputText,
        distanceKm = distanceKm,
        analysis = EcoAnalysis(
            category = EcoCategory.fromApi(category) ?: EcoCategory.OTHER,
            isEcoAction = isEcoAction,
            co2SavedKg = co2SavedKg,
            tip = tip,
            processingTimeMs = processingTimeMs,
        ),
        status = RecordStatus.entries.firstOrNull { it.name == status } ?: RecordStatus.COMPLETE,
    )
}
