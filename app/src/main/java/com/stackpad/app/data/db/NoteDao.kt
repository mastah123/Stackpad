package com.stackpad.app.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    /**
     * Notes that are not in the trash and match [query] (title, content or tags).
     * [query] must already be escaped with [escapeLike]; an empty string matches everything.
     * Ordering is done by the caller.
     */
    @Query(
        """
        SELECT * FROM notes
        WHERE trashedAt IS NULL AND archived = 0 AND (
              :query = ''
           OR title LIKE '%' || :query || '%' ESCAPE '\'
           OR searchText LIKE '%' || :query || '%' ESCAPE '\'
           OR tags LIKE '%' || :query || '%' ESCAPE '\'
        )
        """,
    )
    fun observeActive(query: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE trashedAt IS NULL AND archived = 1 ORDER BY updatedAt DESC")
    fun observeArchived(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE trashedAt IS NOT NULL ORDER BY trashedAt DESC")
    fun observeTrashed(): Flow<List<NoteEntity>>

    /** Raw tag strings of every active note that has tags. */
    @Query("SELECT tags FROM notes WHERE trashedAt IS NULL AND archived = 0 AND tags != ''")
    fun observeTagStrings(): Flow<List<String>>

    @Query("SELECT * FROM notes WHERE trashedAt IS NULL AND archived = 0 ORDER BY updatedAt DESC LIMIT 1")
    suspend fun latestActive(): NoteEntity?

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun get(id: String): NoteEntity?

    @Query("SELECT blocksJson FROM notes")
    suspend fun allBlocksJson(): List<String>

    @Query("SELECT * FROM notes WHERE trashedAt IS NOT NULL AND trashedAt <= :cutoff")
    suspend fun trashedAtOrBefore(cutoff: Long): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE trashedAt IS NULL")
    suspend fun allActive(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE trashedAt IS NOT NULL")
    suspend fun allTrashed(): List<NoteEntity>

    @Upsert
    suspend fun upsert(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE notes SET pinned = :pinned, updatedAt = :now WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean, now: Long)

    @Query("UPDATE notes SET pinned = :pinned, updatedAt = :now WHERE id IN (:ids)")
    suspend fun setPinnedIn(ids: List<String>, pinned: Boolean, now: Long)

    @Query("UPDATE notes SET folderId = :folderId, updatedAt = :now WHERE id IN (:ids)")
    suspend fun setFolderIn(ids: List<String>, folderId: String?, now: Long)

    @Query("UPDATE notes SET color = :color, updatedAt = :now WHERE id = :id")
    suspend fun setColor(id: String, color: Int, now: Long)

    @Query("UPDATE notes SET archived = :archived, updatedAt = :now WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean, now: Long)

    @Query("UPDATE notes SET tags = :tags, updatedAt = :now WHERE id = :id")
    suspend fun setTags(id: String, tags: String, now: Long)

    @Query("UPDATE notes SET trashedAt = :trashedAt, updatedAt = :now WHERE id = :id")
    suspend fun setTrashedAt(id: String, trashedAt: Long?, now: Long)

    @Query("UPDATE notes SET folderId = NULL, updatedAt = :now WHERE folderId = :folderId")
    suspend fun clearFolder(folderId: String, now: Long)
}

/** Escapes the LIKE wildcards so user input is matched literally. */
fun escapeLike(raw: String): String =
    raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
