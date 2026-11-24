package com.cycoel.gymtracker.data.backup

import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

sealed interface BackupArchiveReadResult {
    data class Valid(val entities: ValidatedBackupEntities) : BackupArchiveReadResult
    data class Invalid(val reason: String) : BackupArchiveReadResult
}

/**
 * Reads and writes `.gymbackup` ZIP archives with deterministic SHA-256 checksums,
 * ZIP path-traversal guards, zip-bomb decompression limits, atomic `.tmp` + verify + rename writes,
 * and full semantic validation (PRD §5.15; TA §9).
 */
object BackupArchiveCodec {

    fun writeVerifiedArchiveAtomically(
        payload: BackupPayloadDto,
        destinationFile: File,
    ) {
        val parent = destinationFile.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmpFile = File(parent, "${destinationFile.name}.tmp")
        try {
            writeArchiveToFile(payload, tmpFile)

            // Post-write integrity verification BEFORE committing final file
            when (val verification = readAndValidate(tmpFile)) {
                is BackupArchiveReadResult.Invalid -> {
                    throw IOException("Backup post-write verification failed: ${verification.reason}")
                }
                is BackupArchiveReadResult.Valid -> Unit
            }

            if (destinationFile.exists() && !destinationFile.delete()) {
                throw IOException("Failed to replace existing target file '${destinationFile.name}'.")
            }
            if (!tmpFile.renameTo(destinationFile)) {
                throw IOException("Failed to atomically commit backup file '${destinationFile.name}'.")
            }
        } catch (t: Throwable) {
            tmpFile.delete()
            throw t
        }
    }

    fun writeArchiveToFile(
        payload: BackupPayloadDto,
        targetFile: File,
    ) {
        val encodedEntries = linkedMapOf(
            BackupFormatSpec.ENTRY_MANIFEST to BackupJsonCodec.encodeToUtf8Bytes(payload.manifest),
            BackupFormatSpec.ENTRY_CATEGORIES to BackupJsonCodec.encodeToUtf8Bytes(payload.categories),
            BackupFormatSpec.ENTRY_EXERCISES to BackupJsonCodec.encodeToUtf8Bytes(payload.exercises),
            BackupFormatSpec.ENTRY_EXERCISE_CATEGORIES to BackupJsonCodec.encodeToUtf8Bytes(payload.exerciseCategories),
            BackupFormatSpec.ENTRY_WORKOUT_PLANS to BackupJsonCodec.encodeToUtf8Bytes(payload.workoutPlans),
            BackupFormatSpec.ENTRY_PLAN_EXERCISES to BackupJsonCodec.encodeToUtf8Bytes(payload.planExercises),
            BackupFormatSpec.ENTRY_WORKOUT_SESSIONS to BackupJsonCodec.encodeToUtf8Bytes(payload.workoutSessions),
            BackupFormatSpec.ENTRY_SESSION_EXERCISES to BackupJsonCodec.encodeToUtf8Bytes(payload.sessionExercises),
            BackupFormatSpec.ENTRY_WORKOUT_SETS to BackupJsonCodec.encodeToUtf8Bytes(payload.workoutSets),
            BackupFormatSpec.ENTRY_PERSONAL_RECORDS to BackupJsonCodec.encodeToUtf8Bytes(payload.personalRecords),
        )

        val checksumLines = StringBuilder()
        encodedEntries.forEach { (path, bytes) ->
            checksumLines.append(sha256Hex(bytes)).append("  ").append(path).append('\n')
        }
        val checksumBytes = checksumLines.toString().toByteArray(Charsets.UTF_8)

        FileOutputStream(targetFile).use { fos ->
            ZipOutputStream(BufferedOutputStream(fos, 32 * 1024)).use { zos ->
                encodedEntries.forEach { (path, bytes) ->
                    zos.putNextEntry(ZipEntry(path))
                    zos.write(bytes)
                    zos.closeEntry()
                }
                zos.putNextEntry(ZipEntry(BackupFormatSpec.ENTRY_CHECKSUMS))
                zos.write(checksumBytes)
                zos.closeEntry()
                zos.flush()
            }
            fos.flush()
            runCatching { fos.fd.sync() }
        }
    }

    fun readAndValidate(
        archiveFile: File,
        maxCompressedBytes: Long = BackupFormatSpec.MAX_COMPRESSED_BYTES,
        maxTotalUncompressedBytes: Long = BackupFormatSpec.MAX_TOTAL_UNCOMPRESSED_BYTES,
    ): BackupArchiveReadResult {
        if (!archiveFile.exists() || !archiveFile.isFile) {
            return BackupArchiveReadResult.Invalid("Backup file could not be read.")
        }
        if (archiveFile.length() <= 0L) {
            return BackupArchiveReadResult.Invalid("Backup file is empty.")
        }
        if (archiveFile.length() > maxCompressedBytes) {
            return BackupArchiveReadResult.Invalid("Backup file exceeds the maximum allowed size.")
        }

        val entryBytes = LinkedHashMap<String, ByteArray>()
        try {
            ZipFile(archiveFile).use { zip ->
                val entries = zip.entries()
                var entryCount = 0
                var totalUncompressed = 0L

                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    entryCount++
                    if (entryCount > BackupFormatSpec.MAX_ENTRY_COUNT) {
                        return BackupArchiveReadResult.Invalid("Backup archive contains too many entries.")
                    }

                    val name = entry.name
                    if (isUnsafeZipPath(name)) {
                        return BackupArchiveReadResult.Invalid("Backup archive contains unsafe entry path '$name'.")
                    }
                    if (entry.isDirectory) continue

                    val remainingBudget = maxTotalUncompressedBytes - totalUncompressed
                    val bytes = readBoundedEntry(zip, entry, remainingBudget)
                        ?: return BackupArchiveReadResult.Invalid("Backup archive exceeds safe decompression limit.")
                    totalUncompressed += bytes.size.toLong()

                    if (name in entryBytes) {
                        return BackupArchiveReadResult.Invalid("Backup archive contains duplicate entry '$name'.")
                    }
                    entryBytes[name] = bytes
                }
            }
        } catch (e: Exception) {
            return BackupArchiveReadResult.Invalid("Backup file is not a valid archive (${e.message ?: "corrupted ZIP"}).")
        }

        // Check all required files exist
        val missing = BackupFormatSpec.ALL_REQUIRED_ENTRIES.filter { it !in entryBytes }
        if (missing.isNotEmpty()) {
            return BackupArchiveReadResult.Invalid("Backup archive is incomplete (missing: ${missing.first()}).")
        }

        // Verify SHA-256 checksums before parsing JSON payloads
        val expectedChecksums = parseChecksumsFile(entryBytes.getValue(BackupFormatSpec.ENTRY_CHECKSUMS))
            ?: return BackupArchiveReadResult.Invalid("Backup checksum manifest is malformed.")

        for (requiredPath in BackupFormatSpec.CHECKSUMMED_ENTRIES) {
            val expectedHex = expectedChecksums[requiredPath]
                ?: return BackupArchiveReadResult.Invalid("Missing SHA-256 checksum for '$requiredPath'.")
            val actualHex = sha256Hex(entryBytes.getValue(requiredPath))
            if (!actualHex.equals(expectedHex, ignoreCase = true)) {
                return BackupArchiveReadResult.Invalid("Checksum mismatch for '$requiredPath'. Backup may be corrupted.")
            }
        }

        // Parse manifest first so incompatible future versions fail cleanly before decoding datasets
        val manifest = try {
            BackupJsonCodec.decodeFromUtf8Bytes<BackupManifestDto>(
                entryBytes.getValue(BackupFormatSpec.ENTRY_MANIFEST),
            )
        } catch (e: Exception) {
            return BackupArchiveReadResult.Invalid("Invalid backup manifest (${e.message ?: "parse error"}).")
        }

        if (manifest.format != BackupFormatSpec.FORMAT_IDENTIFIER) {
            return BackupArchiveReadResult.Invalid("Unrecognized backup format '${manifest.format}'.")
        }
        if (manifest.backupFormatVersion < 1 ||
            manifest.backupFormatVersion > BackupFormatSpec.BACKUP_FORMAT_VERSION
        ) {
            return BackupArchiveReadResult.Invalid(
                "Backup format version ${manifest.backupFormatVersion} is newer than supported version ${BackupFormatSpec.BACKUP_FORMAT_VERSION}.",
            )
        }
        if (manifest.roomSchemaVersion < 1 ||
            manifest.roomSchemaVersion > BackupFormatSpec.MAX_SUPPORTED_ROOM_SCHEMA_VERSION
        ) {
            return BackupArchiveReadResult.Invalid(
                "Backup schema version ${manifest.roomSchemaVersion} is newer than supported version ${BackupFormatSpec.MAX_SUPPORTED_ROOM_SCHEMA_VERSION}.",
            )
        }

        // Decode all 9 datasets
        val payload = try {
            BackupPayloadDto(
                manifest = manifest,
                categories = BackupJsonCodec.decodeFromUtf8Bytes(entryBytes.getValue(BackupFormatSpec.ENTRY_CATEGORIES)),
                exercises = BackupJsonCodec.decodeFromUtf8Bytes(entryBytes.getValue(BackupFormatSpec.ENTRY_EXERCISES)),
                exerciseCategories = BackupJsonCodec.decodeFromUtf8Bytes(entryBytes.getValue(BackupFormatSpec.ENTRY_EXERCISE_CATEGORIES)),
                workoutPlans = BackupJsonCodec.decodeFromUtf8Bytes(entryBytes.getValue(BackupFormatSpec.ENTRY_WORKOUT_PLANS)),
                planExercises = BackupJsonCodec.decodeFromUtf8Bytes(entryBytes.getValue(BackupFormatSpec.ENTRY_PLAN_EXERCISES)),
                workoutSessions = BackupJsonCodec.decodeFromUtf8Bytes(entryBytes.getValue(BackupFormatSpec.ENTRY_WORKOUT_SESSIONS)),
                sessionExercises = BackupJsonCodec.decodeFromUtf8Bytes(entryBytes.getValue(BackupFormatSpec.ENTRY_SESSION_EXERCISES)),
                workoutSets = BackupJsonCodec.decodeFromUtf8Bytes(entryBytes.getValue(BackupFormatSpec.ENTRY_WORKOUT_SETS)),
                personalRecords = BackupJsonCodec.decodeFromUtf8Bytes(entryBytes.getValue(BackupFormatSpec.ENTRY_PERSONAL_RECORDS)),
            )
        } catch (e: Exception) {
            return BackupArchiveReadResult.Invalid("Corrupted dataset JSON in backup (${e.message ?: "decode error"}).")
        }

        return when (val validation = BackupValidator.validate(payload)) {
            is BackupValidationResult.Valid -> BackupArchiveReadResult.Valid(validation.entities)
            is BackupValidationResult.Invalid -> BackupArchiveReadResult.Invalid(validation.reason)
        }
    }

    internal fun isUnsafeZipPath(name: String): Boolean {
        if (name.isBlank()) return true
        if (name.startsWith("/") || name.startsWith("\\") || name.contains("\\")) return true
        val segments = name.split('/')
        if (segments.any { it == ".." || it == "." }) return true
        if (name.contains(':')) return true
        return false
    }

    private fun readBoundedEntry(zip: ZipFile, entry: ZipEntry, maxBytes: Long): ByteArray? {
        if (maxBytes < 0L) return null
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0L
        zip.getInputStream(entry).use { input ->
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                total += read
                if (total > maxBytes) return null
                out.write(buf, 0, read)
            }
        }
        return out.toByteArray()
    }

    private fun parseChecksumsFile(bytes: ByteArray): Map<String, String>? {
        val text = bytes.toString(Charsets.UTF_8)
        val result = LinkedHashMap<String, String>()
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
        for (line in lines) {
            val idx = line.indexOf("  ")
            if (idx <= 0) return null
            val hex = line.substring(0, idx).trim()
            val path = line.substring(idx + 2).trim()
            if (hex.length != 64 || path.isEmpty()) return null
            result[path] = hex
        }
        return result
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(HEX_CHARS[(b.toInt() ushr 4) and 0x0F])
            sb.append(HEX_CHARS[b.toInt() and 0x0F])
        }
        return sb.toString()
    }

    private const val HEX_CHARS = "0123456789abcdef"
}
