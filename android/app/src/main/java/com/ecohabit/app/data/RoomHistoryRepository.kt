package com.ecohabit.app.data

import com.ecohabit.app.data.local.HistoryDao
import com.ecohabit.app.data.local.HistoryEntity
import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.HistoryRecord
import com.ecohabit.app.domain.HistoryRepository
import com.ecohabit.app.domain.RecordStatus
import com.ecohabit.app.domain.TransportMode
import com.ecohabit.app.domain.WaitingSave
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map


/** [HistoryRepository] backed by the Room database. Converts between table rows and domain records. */
class RoomHistoryRepository(private val dao: HistoryDao) : HistoryRepository {

    override suspend fun add(inputText: String, distanceKm: Double?, analysis: EcoAnalysis, receivedAt: Long): Long =
        dao.insert(newEntity(inputText, distanceKm, analysis, receivedAt))

    override suspend fun addWaiting(inputText: String, distanceKm: Double?, savedAt: Long): WaitingSave {
        dao.findWaiting(inputText, distanceKm)?.let { return WaitingSave.AlreadyWaiting(it.id) }
        return WaitingSave.Saved(dao.insert(newWaitingEntity(inputText, distanceKm, savedAt)))
    }

    override suspend fun completeWaiting(id: Long, analysis: EcoAnalysis, receivedAt: Long): Boolean =
        dao.completeWaiting(
            id = id,
            category = analysis.category.apiValue,
            isEcoAction = analysis.isEcoAction,
            co2SavedKg = analysis.co2SavedKg,
            tip = analysis.tip,
            processingTimeMs = analysis.processingTimeMs,
            completedAt = receivedAt,
            transportMode = analysis.transportMode?.apiValue,
        ) == 1

    override fun observeAll(): Flow<List<HistoryRecord>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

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
        transportMode = analysis.transportMode?.apiValue,
    )

/** A new row for a request saved without a connection: no result, status WAITING. */
internal fun newWaitingEntity(inputText: String, distanceKm: Double?, savedAt: Long) = HistoryEntity(
    createdAt = savedAt,
    inputText = inputText,
    distanceKm = distanceKm,
    category = null,
    isEcoAction = null,
    co2SavedKg = null,
    tip = null,
    processingTimeMs = null,
    status = RecordStatus.WAITING.name,
    completedAt = null,
)

/**
 * Row -> domain. Values were validated before saving; unknown ones fall back safely instead of crashing.
 * A row is shown as COMPLETE only if it says so **and** has a full result; anything else is WAITING
 * (never shown as a completed result).
 */
internal fun HistoryEntity.toDomain(): HistoryRecord {
    val analysis = if (
        status == RecordStatus.COMPLETE.name && category != null && isEcoAction != null &&
        co2SavedKg != null && tip != null && processingTimeMs != null
    ) {
        EcoAnalysis(
            category = EcoCategory.fromApi(category) ?: EcoCategory.OTHER,
            isEcoAction = isEcoAction,
            co2SavedKg = co2SavedKg,
            tip = tip,
            processingTimeMs = processingTimeMs,
            transportMode = TransportMode.fromApi(transportMode),
        )
    } else {
        null
    }
    return HistoryRecord(
        id = id,
        time = completedAt ?: createdAt,
        inputText = inputText,
        distanceKm = distanceKm,
        analysis = analysis,
        status = if (analysis != null) RecordStatus.COMPLETE else RecordStatus.WAITING,
    )
}
