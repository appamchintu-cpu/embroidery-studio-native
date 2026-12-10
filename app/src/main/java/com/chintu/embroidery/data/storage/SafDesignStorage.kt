package com.chintu.embroidery.data.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.chintu.embroidery.data.model.DesignRecord
import com.chintu.embroidery.data.model.DesignUtils
import com.chintu.embroidery.data.model.PhotoItem
import com.chintu.embroidery.data.model.ScanResult
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class SafDesignStorage(
    private val context: Context,
    private val imageProcessor: ImageProcessor
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun hasPersistedPermissionEntry(treeUri: Uri?): Boolean {
        if (treeUri == null) return false
        val target = treeUri.toString()
        return context.contentResolver.persistedUriPermissions.any {
            it.uri.toString() == target && it.isReadPermission && it.isWritePermission
        }
    }

    fun hasPersistedGrant(treeUri: Uri?): Boolean {
        if (!hasPersistedPermissionEntry(treeUri)) return false
        val root = DocumentFile.fromTreeUri(context, treeUri!!) ?: return false
        return root.exists() && root.canRead()
    }

    fun persistTreePermission(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(treeUri, flags)
    }

    fun getFolderName(treeUri: Uri?): String {
        if (treeUri == null) return "Unknown"
        return DocumentFile.fromTreeUri(context, treeUri)?.name ?: "Embroidery Folder"
    }

    fun scanRootFolder(treeUri: Uri): ScanResult {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: return ScanResult(emptyList(), emptyList())

        val records = mutableListOf<DesignRecord>()
        val skipped = mutableListOf<String>()

        for (child in root.listFiles()) {
            if (!child.isDirectory) continue
            val jsonFile = child.findFile("design.json") ?: continue
            val parsed = runCatching {
                val text = context.contentResolver.openInputStream(jsonFile.uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Unreadable design.json")
                json.decodeFromString<DesignRecord>(text)
            }.getOrNull()

            if (parsed != null && parsed.code.isNotBlank()) {
                records.add(parsed)
            } else {
                skipped.add(child.name ?: "unknown")
            }
        }

        val sorted = records.sortedWith { a, b ->
            val da = a.updatedAt.ifBlank { a.createdAt }
            val db = b.updatedAt.ifBlank { b.createdAt }
            val diff = db.compareTo(da)
            if (diff != 0) diff else a.code.compareTo(b.code)
        }
        return ScanResult(sorted, skipped)
    }

    fun findDesignDir(treeUri: Uri, code: String, create: Boolean = false): DocumentFile? {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        val existing = root.findFile(code)
        if (existing != null && existing.isDirectory) return existing
        return if (create) root.createDirectory(code) else null
    }

    fun resolveDesignFileUri(treeUri: Uri, code: String, filename: String?): Uri? {
        if (filename.isNullOrBlank()) return null
        val dir = findDesignDir(treeUri, code, create = false) ?: return null
        return dir.findFile(filename)?.uri
    }

    fun resolveThumbnailUri(treeUri: Uri, record: DesignRecord): Uri? {
        val dir = findDesignDir(treeUri, record.code, create = false) ?: return null
        val candidates = listOfNotNull(
            record.thumbnailFile,
            record.referenceFile,
            record.completedFiles.firstOrNull()
        )
        for (name in candidates) {
            val file = dir.findFile(name)
            if (file != null && file.exists()) return file.uri
        }
        return null
    }

    fun listPhotoItems(treeUri: Uri, code: String, filenames: List<String>): List<PhotoItem> {
        val dir = findDesignDir(treeUri, code, create = false) ?: return emptyList()
        return filenames.mapNotNull { fname ->
            val doc = dir.findFile(fname) ?: return@mapNotNull null
            if (!doc.exists()) return@mapNotNull null
            val size = doc.length().takeIf { it > 0 } ?: imageProcessor.getFileSize(doc.uri)
            PhotoItem(
                filename = fname,
                uriString = doc.uri.toString(),
                sizeBytes = size
            )
        }
    }

    fun saveDesign(
        treeUri: Uri,
        code: String,
        name: String,
        categories: List<String>,
        notes: String,
        newRefUri: Uri?,
        newCompUris: List<Uri>,
        existingRecord: DesignRecord?,
        removeCompNames: List<String>,
        removeExistingRef: Boolean = false
    ): DesignRecord {
        val cleanCode = DesignUtils.sanitizeCode(code)
        require(cleanCode.isNotEmpty()) { "Design code is required." }

        val designDir = findDesignDir(treeUri, cleanCode, create = true)
            ?: error("Could not create folder for $cleanCode")

        val now = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        var referenceFile = existingRecord?.referenceFile
        var completedFiles = existingRecord?.completedFiles?.toMutableList() ?: mutableListOf()

        if (removeExistingRef && !referenceFile.isNullOrBlank()) {
            designDir.findFile(referenceFile)?.delete()
            referenceFile = null
        }

        for (fname in removeCompNames) {
            designDir.findFile(fname)?.delete()
            completedFiles.remove(fname)
        }

        var thumbSourceUri: Uri? = null
        if (newRefUri != null) {
            val ext = imageProcessor.getExtension(newRefUri)
            val targetName = "original-reference$ext"
            if (!referenceFile.isNullOrBlank() && referenceFile != targetName) {
                designDir.findFile(referenceFile)?.delete()
            }
            copyUriToSafFile(designDir, targetName, newRefUri)
            referenceFile = targetName
            thumbSourceUri = newRefUri
        }

        if (newCompUris.isNotEmpty()) {
            var nextIndex = 1
            val regex = Regex("""^completed-(\d+)\.""")
            for (existing in completedFiles) {
                val match = regex.find(existing)
                if (match != null) {
                    nextIndex = maxOf(nextIndex, match.groupValues[1].toInt() + 1)
                }
            }
            for (uri in newCompUris) {
                val ext = imageProcessor.getExtension(uri)
                val fname = "completed-$nextIndex$ext"
                copyUriToSafFile(designDir, fname, uri)
                completedFiles.add(fname)
                if (thumbSourceUri == null && referenceFile == null) {
                    thumbSourceUri = uri
                }
                nextIndex += 1
            }
        }

        var thumbnailFile = existingRecord?.thumbnailFile
        if (thumbSourceUri == null && (thumbnailFile.isNullOrBlank() || removeExistingRef || removeCompNames.isNotEmpty())) {
            val firstExisting = referenceFile ?: completedFiles.firstOrNull()
            if (firstExisting != null) {
                thumbSourceUri = designDir.findFile(firstExisting)?.uri
            } else {
                if (!thumbnailFile.isNullOrBlank()) {
                    designDir.findFile(thumbnailFile)?.delete()
                    thumbnailFile = null
                }
            }
        }

        if (thumbSourceUri != null) {
            val thumb = imageProcessor.generateThumbnailBytes(thumbSourceUri)
            if (thumb != null) {
                val (bytes, ext) = thumb
                val newThumbName = "thumbnail$ext"
                if (!thumbnailFile.isNullOrBlank() && thumbnailFile != newThumbName) {
                    designDir.findFile(thumbnailFile)?.delete()
                }
                writeBytesToSafFile(designDir, newThumbName, mimeForExt(ext), bytes)
                thumbnailFile = newThumbName
            }
        }

        val record = DesignRecord(
            code = cleanCode,
            name = name.trim(),
            categories = categories.map { it.trim() }.filter { it.isNotEmpty() }.take(2),
            notes = notes.trim(),
            referenceFile = referenceFile,
            completedFiles = completedFiles,
            thumbnailFile = thumbnailFile,
            socialPosted = existingRecord?.socialPosted ?: false,
            socialPostedAt = existingRecord?.socialPostedAt,
            createdAt = existingRecord?.createdAt?.ifBlank { now } ?: now,
            updatedAt = now
        )

        val jsonBytes = json.encodeToString(record).toByteArray(Charsets.UTF_8)
        writeBytesToSafFile(designDir, "design.json", "application/json", jsonBytes)
        return record
    }

    fun deleteDesignFolder(treeUri: Uri, code: String): Boolean {
        val dir = findDesignDir(treeUri, code, create = false) ?: return false
        return dir.delete()
    }

    fun copyUriToSafFile(dir: DocumentFile, filename: String, sourceUri: Uri) {
        val mime = context.contentResolver.getType(sourceUri) ?: mimeForExt(filename.substringAfterLast('.', ""))
        dir.findFile(filename)?.delete()
        val dest = dir.createFile(mime, filename) ?: error("Cannot create $filename")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            context.contentResolver.openOutputStream(dest.uri, "wt")?.use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            } ?: error("Cannot open output stream for $filename")
        } ?: error("Cannot open input stream for $sourceUri")
    }

    fun writeBytesToSafFile(dir: DocumentFile, filename: String, mime: String, bytes: ByteArray) {
        dir.findFile(filename)?.delete()
        val dest = dir.createFile(mime, filename) ?: error("Cannot create $filename")
        context.contentResolver.openOutputStream(dest.uri, "wt")?.use { output ->
            output.write(bytes)
        } ?: error("Cannot open output stream for $filename")
    }

    private fun mimeForExt(ext: String): String {
        return when (ext.lowercase().trimStart('.')) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "json" -> "application/json"
            else -> "application/octet-stream"
        }
    }
}
