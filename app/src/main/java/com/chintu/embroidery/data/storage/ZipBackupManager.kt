package com.chintu.embroidery.data.storage

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.chintu.embroidery.data.model.DesignRecord
import com.chintu.embroidery.data.model.DesignUtils
import com.chintu.embroidery.data.model.ImportResult
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ZipBackupManager(
    private val context: Context,
    private val storage: SafDesignStorage
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun exportDesignsToZip(treeUri: Uri, records: List<DesignRecord>, destZipUri: Uri): Int {
        var fileCount = 0
        context.contentResolver.openOutputStream(destZipUri, "wt")?.use { rawOut ->
            ZipOutputStream(rawOut).use { zos ->
                for (record in records) {
                    val dir = storage.findDesignDir(treeUri, record.code, create = false) ?: continue
                    val filesToPack = buildList {
                        add("design.json")
                        record.referenceFile?.let { add(it) }
                        addAll(record.completedFiles)
                        record.thumbnailFile?.let { add(it) }
                    }.distinct()

                    for (fname in filesToPack) {
                        val doc = dir.findFile(fname) ?: continue
                        if (!doc.exists()) continue
                        val (size, crc) = computeSizeAndCrc(doc.uri) ?: continue

                        val entry = ZipEntry("Embroidery/${record.code}/$fname").apply {
                            method = ZipEntry.STORED
                            this.size = size
                            this.compressedSize = size
                            this.crc = crc
                        }
                        zos.putNextEntry(entry)
                        context.contentResolver.openInputStream(doc.uri)?.use { input ->
                            input.copyTo(zos, bufferSize = 64 * 1024)
                        }
                        zos.closeEntry()
                        fileCount += 1
                    }
                }
            }
        } ?: error("Could not open destination ZIP file.")
        return fileCount
    }

    fun importZipToFolder(
        treeUri: Uri,
        zipUri: Uri,
        existingCodes: Set<String>,
        overwriteExisting: Boolean
    ): ImportResult {
        val tempRoot = File(context.cacheDir, "zip_import_temp").apply {
            deleteRecursively()
            mkdirs()
        }

        try {
            val groupedFolders = linkedMapOf<String, MutableList<Pair<String, File>>>()
            var entryIndex = 0

            context.contentResolver.openInputStream(zipUri)?.use { rawIn ->
                ZipInputStream(rawIn).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val cleanPath = entry.name.replace('\\', '/').trimStart('/')
                            val parts = cleanPath.split('/').filter { it.isNotEmpty() }
                            if (parts.size >= 2 && parts.none { it == ".." || it == "." }) {
                                val fname = parts.last()
                                val rawCode = parts[parts.size - 2]
                                val code = DesignUtils.sanitizeCode(rawCode)
                                if (code.isNotEmpty() && fname.isNotEmpty()) {
                                    val tempFile = File(tempRoot, "${entryIndex++}_$fname")
                                    FileOutputStream(tempFile).use { out ->
                                        zis.copyTo(out, bufferSize = 64 * 1024)
                                    }
                                    groupedFolders.getOrPut(code) { mutableListOf() }.add(fname to tempFile)
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: error("Could not open selected ZIP file.")

            var importedCount = 0
            val skipped = mutableListOf<String>()

            for ((folderCode, items) in groupedFolders) {
                val metaPair = items.firstOrNull { it.first == "design.json" }
                if (metaPair == null) {
                    skipped.add("$folderCode (missing design.json)")
                    continue
                }

                val parsedMeta = runCatching {
                    json.decodeFromString<DesignRecord>(metaPair.second.readText())
                }.getOrNull()

                if (parsedMeta == null || parsedMeta.code.isBlank()) {
                    skipped.add("$folderCode (invalid design.json)")
                    continue
                }

                val cleanCode = DesignUtils.sanitizeCode(parsedMeta.code).ifEmpty { folderCode }
                if (existingCodes.contains(cleanCode) && !overwriteExisting) {
                    skipped.add("$cleanCode (already exists)")
                    continue
                }

                val targetDir = storage.findDesignDir(treeUri, cleanCode, create = true)
                if (targetDir == null) {
                    skipped.add("$cleanCode (cannot create folder)")
                    continue
                }

                for ((fname, tempFile) in items) {
                    if (fname == "design.json") continue
                    copyLocalFileToSaf(targetDir, fname, tempFile)
                }

                val normalizedRecord = parsedMeta.copy(code = cleanCode)
                storage.writeBytesToSafFile(
                    targetDir,
                    "design.json",
                    "application/json",
                    json.encodeToString(normalizedRecord).toByteArray(Charsets.UTF_8)
                )
                importedCount += 1
            }

            return ImportResult(
                importedCount = importedCount,
                skippedCount = skipped.size,
                skippedDetails = skipped
            )
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    private fun copyLocalFileToSaf(dir: DocumentFile, filename: String, file: File) {
        val mime = when (filename.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "application/octet-stream"
        }
        dir.findFile(filename)?.delete()
        val dest = dir.createFile(mime, filename) ?: error("Cannot create $filename")
        FileInputStream(file).use { input ->
            context.contentResolver.openOutputStream(dest.uri, "wt")?.use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        }
    }

    private fun computeSizeAndCrc(uri: Uri): Pair<Long, Long>? {
        val crc = CRC32()
        var total = 0L
        val buf = ByteArray(64 * 1024)
        context.contentResolver.openInputStream(uri)?.use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                crc.update(buf, 0, read)
                total += read
            }
        } ?: return null
        return total to crc.value
    }
}
