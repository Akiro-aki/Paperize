package com.anthonyla.paperize.data.repository

import androidx.room.withTransaction
import com.anthonyla.paperize.core.ScreenType
import com.anthonyla.paperize.data.database.PaperizeDatabase
import com.anthonyla.paperize.data.database.entities.WallpaperCurrentEntity
import com.anthonyla.paperize.data.database.entities.WallpaperHistoryEntity
import com.anthonyla.paperize.data.mapper.toDomainModel
import com.anthonyla.paperize.domain.model.SortOption
import com.anthonyla.paperize.domain.model.Wallpaper
import com.anthonyla.paperize.domain.repository.WallpaperRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class WallpaperRepositoryImpl @Inject constructor(
    private val database: PaperizeDatabase
) : WallpaperRepository {

    private val wallpaperDao = database.wallpaperDao()
    private val wallpaperQueueDao = database.wallpaperQueueDao()
    private val wallpaperCurrentDao = database.wallpaperCurrentDao()
    private val wallpaperHistoryDao = database.wallpaperHistoryDao()

    override suspend fun getWallpaperById(wallpaperId: String): Wallpaper? =
        wallpaperDao.getWallpaperById(wallpaperId)?.toDomainModel()

    override suspend fun getAndDequeueWallpaper(
        albumId: String,
        screenType: ScreenType,
        shuffle: Boolean,
        order: SortOption?
    ): Wallpaper? =
        withFilledQueue(albumId, screenType, shuffle, order) {
            val next = wallpaperQueueDao.getNextWallpaperInQueue(albumId, screenType) ?: return@withFilledQueue null
            wallpaperQueueDao.deleteQueueItem(albumId, screenType, next.id)
            next.toDomainModel()
        }

    override suspend fun removeWallpaperFromQueue(
        albumId: String,
        screenType: ScreenType,
        wallpaperId: String,
        shuffle: Boolean,
        order: SortOption?
    ) {
        withFilledQueue(albumId, screenType, shuffle, order) {
            wallpaperQueueDao.deleteQueueItem(albumId, screenType, wallpaperId)
        }
    }

    override suspend fun restoreWallpaperToQueueFront(
        albumId: String,
        screenType: ScreenType,
        wallpaperId: String
    ) {
        wallpaperQueueDao.restoreQueueItem(albumId, screenType, wallpaperId)
    }

    private suspend fun <T> withFilledQueue(
        albumId: String,
        screenType: ScreenType,
        shuffle: Boolean,
        order: SortOption?,
        edit: suspend () -> T
    ): T = database.withTransaction {
        fillQueueIfEmpty(albumId, screenType, shuffle, order)
        edit()
    }

    private suspend fun fillQueueIfEmpty(albumId: String, screenType: ScreenType, shuffle: Boolean, order: SortOption?) {
        if (wallpaperQueueDao.getNextWallpaperInQueue(albumId, screenType) != null) return
        val otherScreen = if (shuffle) when (screenType) {
            ScreenType.HOME -> ScreenType.LOCK
            ScreenType.LOCK -> ScreenType.HOME
            else -> null
        } else null
        val otherQueue = otherScreen?.let { wallpaperQueueDao.getQueuedWallpaperIds(albumId, it) }.orEmpty()
        val ordered = orderedIds(albumId, order)
        val ids = if (shuffle) QueueBuilder.mergeWithExistingQueue(otherQueue, ordered) else ordered
        wallpaperQueueDao.rebuildQueue(albumId, screenType, ids)
        if (otherScreen != null && otherQueue.isEmpty()) {
            wallpaperQueueDao.rebuildQueue(albumId, otherScreen, ids)
        }
    }

    override suspend fun startSequenceAfter(
        albumId: String,
        screenType: ScreenType,
        wallpaperId: String,
        order: SortOption?
    ) {
        database.withTransaction { rebuildQueueAfter(albumId, screenType, wallpaperId, order) }
    }

    override suspend fun reorderQueues(order: SortOption?) {
        database.withTransaction {
            wallpaperQueueDao.clearAllQueues()
            wallpaperCurrentDao.getCurrentWallpapers().forEach {
                rebuildQueueAfter(it.albumId, it.screenType, it.wallpaperId, order)
            }
        }
    }

    private suspend fun rebuildQueueAfter(albumId: String, screenType: ScreenType, wallpaperId: String, order: SortOption?) {
        val ordered = orderedIds(albumId, order)
        wallpaperQueueDao.rebuildQueue(albumId, screenType, QueueBuilder.idsAfter(ordered, wallpaperId))
    }

    private suspend fun orderedIds(albumId: String, order: SortOption?): List<String> =
        if (order == null) {
            wallpaperDao.getOrderedWallpaperIdsByAlbum(albumId)
        } else {
            wallpaperDao.getOrderedWallpapersByAlbum(albumId)
                .map { it.toDomainModel() }
                .sortedWith(order.wallpaperComparator)
                .map { it.id }
        }

    override suspend fun clearAllQueues() {
        wallpaperQueueDao.clearAllQueues()
    }

    override fun getCurrentWallpaperFlow(albumId: String, screenType: ScreenType): Flow<Wallpaper?> =
        wallpaperCurrentDao.getCurrentWallpaperFlow(albumId, screenType).map { it?.toDomainModel() }

    override suspend fun setCurrentWallpaper(albumId: String, screenType: ScreenType, wallpaperId: String) {
        database.withTransaction {
            val replaced = wallpaperCurrentDao.getCurrentWallpaperId(albumId, screenType)
            if (replaced != null && replaced != wallpaperId) {
                wallpaperHistoryDao.insert(WallpaperHistoryEntity(albumId = albumId, screenType = screenType, wallpaperId = replaced))
                wallpaperHistoryDao.trim(albumId, screenType, HISTORY_SIZE)
            }
            upsertCurrent(albumId, screenType, wallpaperId)
        }
    }

    override suspend fun getPreviousWallpaper(albumId: String, screenType: ScreenType): Wallpaper? =
        wallpaperHistoryDao.getLatest(albumId, screenType)?.toDomainModel()

    override suspend fun forgetPreviousWallpaper(albumId: String, screenType: ScreenType) {
        wallpaperHistoryDao.deleteLatest(albumId, screenType)
    }

    override suspend fun stepBack(albumId: String, screenTypes: List<ScreenType>, wallpaperId: String) {
        val history = screenTypes.first()
        database.withTransaction {
            wallpaperHistoryDao.deleteLatest(albumId, history)
            for (screenType in screenTypes) {
                wallpaperQueueDao.deleteQueueItem(albumId, screenType, wallpaperId)
                wallpaperCurrentDao.getCurrentWallpaperId(albumId, screenType)
                    ?.let { wallpaperQueueDao.restoreQueueItem(albumId, screenType, it) }
                upsertCurrent(albumId, screenType, wallpaperId)
                if (screenType != history) {
                    wallpaperHistoryDao.clear(albumId, screenType)
                    wallpaperHistoryDao.copy(albumId, history, screenType)
                }
            }
        }
    }

    private suspend fun upsertCurrent(albumId: String, screenType: ScreenType, wallpaperId: String) {
        wallpaperCurrentDao.upsertCurrentWallpaper(
            WallpaperCurrentEntity(albumId = albumId, screenType = screenType, wallpaperId = wallpaperId)
        )
    }

    private companion object {
        const val HISTORY_SIZE = 50
    }
}
