package com.masar.organizer.core

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.util.Locale

object MediaStoreScanner {

    fun queryMediaFiles(context: Context, exclusions: Set<String>): List<FileRecord> {
        val uris: List<Uri> = buildList {
            add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            add(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
            }
        }

        val collected = LinkedHashMap<String, FileRecord>()
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED
        )

        for (uri in uris) {
            runCatching {
                context.contentResolver.query(
                    uri,
                    projection,
                    null,
                    null,
                    "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                    val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                    val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)

                    while (cursor.moveToNext()) {
                        val path = if (dataCol >= 0) cursor.getString(dataCol) else null
                        if (path.isNullOrBlank()) continue
                        if (Classifier.isPathExcluded(path, exclusions)) continue

                        val fileObj = File(path)
                        if (!fileObj.exists() || !fileObj.isFile) continue

                        val name = if (nameCol >= 0) cursor.getString(nameCol) ?: fileObj.name else fileObj.name
                        val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else fileObj.length()
                        val modSec = if (modCol >= 0) cursor.getLong(modCol) else (fileObj.lastModified() / 1000L)
                        val rowId = if (idCol >= 0) cursor.getLong(idCol).toString() else path
                        val ext = fileObj.extension.let {
                            if (it.isNotEmpty()) ".${it.lowercase(Locale.US)}" else ""
                        }

                        collected[path] = FileRecord(
                            id = "ms-$rowId-${path.hashCode()}",
                            path = path,
                            name = name,
                            extension = ext,
                            sizeBytes = if (size > 0L) size else fileObj.length(),
                            modifiedMs = modSec * 1000L,
                            category = Classifier.classifyExtension(ext),
                            rootVolume = fileObj.parentFile?.path ?: "/"
                        )
                    }
                }
            }
        }
        return collected.values.toList()
    }
}
