package com.anthonyla.paperize.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.anthonyla.paperize.core.ScreenType
import com.anthonyla.paperize.data.database.entities.WallpaperEntity
import com.anthonyla.paperize.data.database.entities.WallpaperHistoryEntity

@Dao
interface WallpaperHistoryDao {
    @Insert
    suspend fun insert(entry: WallpaperHistoryEntity)

    @Query("""
        DELETE FROM wallpaper_history WHERE albumId = :albumId AND screenType = :screenType AND id NOT IN (
            SELECT id FROM wallpaper_history WHERE albumId = :albumId AND screenType = :screenType
            ORDER BY id DESC LIMIT :keep
        )
    """)
    suspend fun trim(albumId: String, screenType: ScreenType, keep: Int)

    @Query("""
        SELECT w.* FROM wallpapers w
        INNER JOIN wallpaper_history h ON w.id = h.wallpaperId
        WHERE h.albumId = :albumId AND h.screenType = :screenType
        ORDER BY h.id DESC
        LIMIT 1
    """)
    suspend fun getLatest(albumId: String, screenType: ScreenType): WallpaperEntity?

    @Query("""
        DELETE FROM wallpaper_history WHERE id = (
            SELECT id FROM wallpaper_history WHERE albumId = :albumId AND screenType = :screenType AND wallpaperId = :wallpaperId
            ORDER BY id DESC LIMIT 1
        )
    """)
    suspend fun deleteLatest(albumId: String, screenType: ScreenType, wallpaperId: String)
}
