package com.anthonyla.paperize.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.anthonyla.paperize.core.RotationOrder
import com.anthonyla.paperize.data.database.entities.WallpaperEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WallpaperDao {
    @Query("DELETE FROM wallpapers WHERE albumId = :albumId AND id IN (:ids)")
    suspend fun deleteAlbumWallpapers(albumId: String, ids: List<String>): Int

    @Query("SELECT uri FROM wallpapers WHERE albumId = :albumId AND folderId IS :folderId")
    suspend fun getUrisInCollection(albumId: String, folderId: String?): List<String>

    @Query("DELETE FROM wallpapers WHERE albumId = :albumId AND folderId IS :folderId AND uri IN (:uris)")
    suspend fun deleteUrisInCollection(albumId: String, folderId: String?, uris: List<String>): Int

    @Query("SELECT COALESCE(MAX(displayOrder), -1) FROM wallpapers WHERE albumId = :albumId")
    suspend fun getMaxOrder(albumId: String): Int

    @Query("SELECT uri FROM wallpapers WHERE albumId = :albumId ORDER BY folderId IS NOT NULL, displayOrder, id LIMIT 1")
    suspend fun getAlbumCoverUri(albumId: String): String?

    @Query("SELECT * FROM wallpapers WHERE id = :wallpaperId")
    suspend fun getWallpaperById(wallpaperId: String): WallpaperEntity?

    @Query("SELECT * FROM wallpapers WHERE albumId = :albumId ORDER BY displayOrder, id")
    fun getAlbumWallpapersFlow(albumId: String): Flow<List<WallpaperEntity>>

    @Query("UPDATE wallpapers SET displayOrder = :displayOrder WHERE albumId = :albumId AND id = :id")
    suspend fun setDisplayOrder(albumId: String, id: String, displayOrder: Int)

    @Insert
    suspend fun insertWallpapers(wallpapers: List<WallpaperEntity>)

    // CUSTOM matches no case, so it and ties fall through to the album order
    @Query("""
        SELECT id FROM wallpapers WHERE albumId = :albumId ORDER BY
            CASE :order WHEN 'NAME_ASC' THEN fileName END COLLATE NOCASE ASC,
            CASE :order WHEN 'NAME_DESC' THEN fileName END COLLATE NOCASE DESC,
            CASE :order WHEN 'DATE_ADDED_ASC' THEN addedAt END ASC,
            CASE :order WHEN 'DATE_ADDED_DESC' THEN addedAt END DESC,
            CASE :order WHEN 'DATE_MODIFIED_ASC' THEN dateModified END ASC,
            CASE :order WHEN 'DATE_MODIFIED_DESC' THEN dateModified END DESC,
            displayOrder, id
    """)
    suspend fun getOrderedWallpaperIdsByAlbum(albumId: String, order: RotationOrder): List<String>
}
