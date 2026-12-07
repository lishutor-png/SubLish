package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val projectName: String,
  val mediaUri: String,
  val mediaFileName: String,
  val mediaMimeType: String,
  val mediaSizeBytes: Long,
  val mediaDurationMs: Long,
  val isVideo: Boolean,
  val subtitleUri: String,
  val subtitleFileName: String,
  val subtitleFormat: String,
  val subtitleSizeBytes: Long,
  val cueCount: Int,
  val warningCount: Int,
  val workingCopyPath: String,
  val microDvdFps: Double? = null,
  val lastExportUri: String? = null,
  val lastEditedAt: Long = System.currentTimeMillis(),
  val syncHistoryJson: String = "[]",
  val repairHistoryJson: String = "[]",
  val lastWorkStatus: String = "Baru dibuat",
)
