package com.proj.hslnav.core.data.recording

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

/** 20 GiB total cap for on-device field recordings (`JON-66`). */
const val DEFAULT_FIELD_RECORDING_MAX_BYTES: Long = 20L * 1024L * 1024L * 1024L

internal data class StorageSnapshot(
    val fileCount: Int,
    val totalSizeBytes: Long,
)

/**
 * Manages JSONL field-recording files in [directory]. Thread-safe via synchronization so normal
 * background writes and synchronous crash writes never interleave partial lines.
 */
internal class FieldRecordingStorage(
    resolveDirectory: () -> File,
    private val maxTotalBytes: Long = DEFAULT_FIELD_RECORDING_MAX_BYTES,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    constructor(
        directory: File,
        maxTotalBytes: Long = DEFAULT_FIELD_RECORDING_MAX_BYTES,
        clockMillis: () -> Long = System::currentTimeMillis,
    ) : this({ directory }, maxTotalBytes, clockMillis)

    /** Android reads the disk to find the directory, so the thread that writes has to do it. */
    private val directory by lazy(resolveDirectory)
    private val lock = Any()
    private var activeFile: File? = null
    private var fileStream: FileOutputStream? = null
    private var buffered: BufferedOutputStream? = null
    private var bytesWrittenSinceCleanup: Long = 0L
    private var currentFileSizeBytes: Long = 0L
    private var cachedFinishedBytes: Long = 0L

    fun snapshot(): StorageSnapshot = synchronized(lock) {
        val files = directory.listRecordingFiles()
        StorageSnapshot(
            fileCount = files.size,
            totalSizeBytes = files.sumOf(File::length),
        )
    }

    /** Opens a brand-new JSONL file for this recording session. Throws [IOException] on disk failure. */
    @Throws(IOException::class)
    fun openNewFile(): File = synchronized(lock) {
        closeActiveLocked()
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create recordings directory: ${directory.absolutePath}")
        }
        evictOldestFinishedLocked(incomingBytes = 0L)
        val file = File(directory, nextFileName(clockMillis()))
        val fos = FileOutputStream(file, true)
        activeFile = file
        fileStream = fos
        buffered = BufferedOutputStream(fos, WRITE_BUFFER_BYTES)
        bytesWrittenSinceCleanup = 0L
        currentFileSizeBytes = file.length()
        cachedFinishedBytes = finishedFilesBytesLocked()
        file
    }

    /** Appends one JSONL line. Enforces the storage cap without ever deleting the active file. */
    @Throws(IOException::class)
    fun appendLine(line: String, flushNow: Boolean, syncToDisk: Boolean = false) = synchronized(lock) {
        val out = buffered ?: openAndGetStreamLocked()
        val bytes = (line + "\n").toByteArray(StandardCharsets.UTF_8)
        bytesWrittenSinceCleanup += bytes.size
        if (bytesWrittenSinceCleanup >= CLEANUP_CHECK_INTERVAL_BYTES ||
            cachedFinishedBytes + currentFileSizeBytes + bytes.size > maxTotalBytes
        ) {
            evictOldestFinishedLocked(incomingBytes = bytes.size.toLong())
            bytesWrittenSinceCleanup = 0L
        }
        if (cachedFinishedBytes + currentFileSizeBytes + bytes.size > maxTotalBytes) {
            throw IOException("Field recording storage limit reached (${formatCapLabel(maxTotalBytes)}).")
        }
        out.write(bytes)
        currentFileSizeBytes += bytes.size
        if (flushNow || syncToDisk) {
            out.flush()
        }
        if (syncToDisk) {
            runCatching { fileStream?.fd?.sync() }
        }
    }

    @Throws(IOException::class)
    fun flush() = synchronized(lock) {
        buffered?.flush()
    }

    fun close() = synchronized(lock) {
        closeActiveLocked()
    }

    @Throws(IOException::class)
    fun deleteAll(): StorageSnapshot = synchronized(lock) {
        closeActiveLocked()
        val files = directory.listRecordingFiles()
        var failed = false
        files.forEach { file ->
            if (file.exists() && !file.delete()) {
                failed = true
            }
        }
        if (failed) {
            throw IOException("Some recording files could not be deleted.")
        }
        snapshot()
    }

    @Throws(IOException::class)
    private fun openAndGetStreamLocked(): BufferedOutputStream {
        openNewFile()
        return requireNotNull(buffered)
    }

    private fun evictOldestFinishedLocked(incomingBytes: Long) {
        val finishedFiles = directory.listRecordingFiles()
            .filter { it != activeFile }
            .sortedWith(compareBy(File::lastModified, File::getName))
        var total = totalSizeBytesLocked() + incomingBytes
        for (candidate in finishedFiles) {
            if (total <= maxTotalBytes) break
            val size = candidate.length()
            if (candidate.delete()) {
                total = (total - size).coerceAtLeast(0L)
            }
        }
        cachedFinishedBytes = finishedFilesBytesLocked()
    }

    private fun finishedFilesBytesLocked(): Long =
        directory.listRecordingFiles().filter { it != activeFile }.sumOf(File::length)

    private fun totalSizeBytesLocked(): Long {
        val files = directory.listRecordingFiles()
        return files.sumOf { file ->
            if (file == activeFile) maxOf(file.length(), currentFileSizeBytes) else file.length()
        }
    }

    private fun closeActiveLocked() {
        runCatching { buffered?.flush() }
        runCatching { buffered?.close() }
        runCatching { fileStream?.close() }
        buffered = null
        fileStream = null
        activeFile = null
        currentFileSizeBytes = 0L
        bytesWrittenSinceCleanup = 0L
        cachedFinishedBytes = 0L
    }

    companion object {
        const val DIRECTORY_NAME = "field-recordings"
        private const val WRITE_BUFFER_BYTES = 16 * 1024
        private const val CLEANUP_CHECK_INTERVAL_BYTES = 256L * 1024L
        private val FILE_TIME_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC)

        fun nextFileName(epochMillis: Long): String {
            val stamp = FILE_TIME_FORMAT.format(Instant.ofEpochMilli(epochMillis))
            val shortId = UUID.randomUUID().toString().substring(0, 8)
            return "hslnav-$stamp-$shortId$RECORDING_FILE_EXTENSION"
        }
    }
}

private const val RECORDING_FILE_EXTENSION = ".jsonl"
private const val BYTES_PER_MB = 1024L * 1024L
private const val BYTES_PER_GB = 1024L * 1024L * 1024L

private fun File.listRecordingFiles(): List<File> =
    listFiles { file -> file.isFile && file.name.endsWith(RECORDING_FILE_EXTENSION) }
        ?.toList()
        .orEmpty()

private fun formatCapLabel(bytes: Long): String = when {
    bytes >= BYTES_PER_GB -> "${bytes / BYTES_PER_GB} GB"
    bytes >= BYTES_PER_MB -> "${bytes / BYTES_PER_MB} MB"
    else -> "$bytes B"
}
