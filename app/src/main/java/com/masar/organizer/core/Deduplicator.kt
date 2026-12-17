package com.masar.organizer.core

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale

object Deduplicator {

    private const val PARTIAL_BYTES = 65_536
    private const val BUFFER_BYTES = 262_144

    fun computePartialHash(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val length = file.length()
        RandomAccessFile(file, "r").use { raf ->
            val buf = ByteArray(PARTIAL_BYTES)
            val headRead = raf.read(buf)
            if (headRead > 0) digest.update(buf, 0, headRead)
            if (length > PARTIAL_BYTES * 2L) {
                raf.seek(length - PARTIAL_BYTES)
                val tailRead = raf.read(buf)
                if (tailRead > 0) digest.update(buf, 0, tailRead)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun computeFullSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(BUFFER_BYTES)
        file.inputStream().use { input ->
            var read = input.read(buf)
            while (read != -1) {
                digest.update(buf, 0, read)
                read = input.read(buf)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun selectKeptFile(
        files: List<FileRecord>,
        rule: KeepRule,
        preferredPrefix: String? = null,
        manualOverrideId: String? = null
    ): FileRecord {
        if (manualOverrideId != null) {
            files.firstOrNull { it.id == manualOverrideId }?.let { return it }
        }
        return when (rule) {
            KeepRule.OLDEST -> files.minWith(compareBy<FileRecord> { it.modifiedMs }.thenBy { it.path })
            KeepRule.NEWEST -> files.maxWith(compareBy<FileRecord> { it.modifiedMs }.thenBy { -it.path.length })
            KeepRule.PREFERRED_PATH -> {
                val pref = preferredPrefix?.trim()?.lowercase(Locale.US).orEmpty()
                if (pref.isEmpty()) {
                    files.minWith(compareBy<FileRecord> { it.modifiedMs }.thenBy { it.path })
                } else {
                    files.minWith(
                        compareBy<FileRecord> {
                            if (it.path.lowercase(Locale.US).startsWith(pref)) 0 else 1
                        }.thenBy { it.modifiedMs }.thenBy { it.path.length }
                    )
                }
            }
            KeepRule.SHORTEST_PATH -> files.minWith(compareBy<FileRecord> { it.path.length }.thenBy { it.modifiedMs })
        }
    }

    fun findDuplicates(
        records: List<FileRecord>,
        keepRule: KeepRule = KeepRule.OLDEST,
        preferredPrefix: String? = null,
        manualOverrides: Map<String, String> = emptyMap()
    ): List<DuplicateGroup> {
        val sizeBuckets = records.filter { it.sizeBytes > 0L }.groupBy { it.sizeBytes }

        val partialBuckets = mutableMapOf<Pair<Long, String>, MutableList<FileRecord>>()
        for ((size, bucket) in sizeBuckets) {
            if (bucket.size < 2) continue
            for (rec in bucket) {
                val f = File(rec.path)
                if (!f.exists()) continue
                val partial = rec.partialHash ?: runCatching { computePartialHash(f) }.getOrNull() ?: continue
                rec.partialHash = partial
                partialBuckets.getOrPut(size to partial) { mutableListOf() }.add(rec)
            }
        }

        val fullBuckets = mutableMapOf<String, MutableList<FileRecord>>()
        for (bucket in partialBuckets.values) {
            if (bucket.size < 2) continue
            for (rec in bucket) {
                val f = File(rec.path)
                if (!f.exists()) continue
                val full = rec.sha256 ?: runCatching { computeFullSha256(f) }.getOrNull() ?: continue
                rec.sha256 = full
                fullBuckets.getOrPut(full) { mutableListOf() }.add(rec)
            }
        }

        return fullBuckets.entries
            .filter { it.value.size >= 2 }
            .map { (sha, matched) ->
                val kept = selectKeptFile(matched, keepRule, preferredPrefix, manualOverrides[sha])
                val candidates = matched.filter { it.id != kept.id }
                DuplicateGroup(
                    sha256 = sha,
                    sizeBytes = kept.sizeBytes,
                    keptFile = kept,
                    candidates = candidates
                )
            }
            .sortedByDescending { it.sizeBytes * it.candidates.size }
    }
}
