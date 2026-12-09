package com.githubhub.pro.data.local

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "reports", primaryKeys = ["repo", "runId"])
data class ReportEntity(
    val repo: String, val runId: Long, val runNumber: Int, val branch: String, val sha: String,
    val status: String, val conclusion: String?, val durationSec: Long,
    val totalJobs: Int, val failedJobs: Int, val failedSteps: String,
    val errors: Int, val warnings: Int, val rootTitle: String?, val rootMessage: String?,
    val artifactBytes: Long, val diagKeys: String, val reportText: String, val createdAt: Long,
)
@Entity(tableName = "uploads")
data class UploadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val account: String, val repo: String, val branch: String, val commitSha: String,
    val fileCount: Int, val message: String, val at: Long,
)
@Entity(tableName = "patches")
data class PatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val repo: String, val branch: String, val path: String, val before: String, val after: String,
    val explanation: String, val commitSha: String?, val at: Long, val rolledBack: Boolean = false,
)

@Dao interface HubDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveReport(r: ReportEntity)
    @Query("SELECT * FROM reports ORDER BY createdAt DESC") fun reports(): Flow<List<ReportEntity>>
    @Query("SELECT * FROM reports WHERE repo=:repo AND runId=:id") suspend fun report(repo: String, id: Long): ReportEntity?
    @Query("DELETE FROM reports") suspend fun clearReports()
    @Insert suspend fun addUpload(u: UploadEntity)
    @Query("SELECT * FROM uploads ORDER BY at DESC LIMIT 100") fun uploads(): Flow<List<UploadEntity>>
    @Query("DELETE FROM uploads") suspend fun clearUploads()
    @Insert suspend fun addPatch(p: PatchEntity): Long
    @Query("SELECT * FROM patches ORDER BY at DESC") fun patches(): Flow<List<PatchEntity>>
    @Query("UPDATE patches SET rolledBack=1 WHERE id=:id") suspend fun markRolledBack(id: Long)
    @Query("DELETE FROM patches") suspend fun clearPatches()
}

@Database(entities = [ReportEntity::class, UploadEntity::class, PatchEntity::class], version = 1, exportSchema = false)
abstract class HubDb : RoomDatabase() {
    abstract fun dao(): HubDao
    companion object {
        fun create(ctx: Context) = Room.databaseBuilder(ctx, HubDb::class.java, "hub.db").build()
    }
}
