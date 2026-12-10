package com.chintu.embroidery.data.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.content.FileProvider
import com.chintu.embroidery.data.model.DesignRecord
import com.chintu.embroidery.data.storage.ImageProcessor
import com.chintu.embroidery.data.storage.SafDesignStorage
import java.io.File
import java.io.FileOutputStream

data class PreparedShare(
    val intent: Intent,
    val caption: String,
    val toastMessage: String? = null
)

class NativeShareManager(
    private val context: Context,
    private val storage: SafDesignStorage,
    private val imageProcessor: ImageProcessor
) {
    private fun authority(): String = "${context.packageName}.fileprovider"

    fun buildCaption(records: List<DesignRecord>): String {
        val header = if (records.size > 1) "Embroidery Designs:" else "Embroidery Design:"
        val lines = records.joinToString("\n") { r ->
            if (r.name.isNotBlank()) "• ${r.code} (${r.name})" else "• ${r.code}"
        }
        return "$header\n$lines"
    }

    fun copyToClipboardOnMain(text: String): Boolean {
        return runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Embroidery Design Caption", text))
            true
        }.getOrDefault(false)
    }

    fun showToastOnMain(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    fun prepareWhatsAppShare(treeUri: Uri, records: List<DesignRecord>): PreparedShare? {
        return prepareStandardShare(
            treeUri = treeUri,
            records = records,
            preferWhatsApp = true,
            chooserTitle = "Share to WhatsApp"
        )
    }

    fun prepareGeneralShare(treeUri: Uri, records: List<DesignRecord>): PreparedShare? {
        return prepareStandardShare(
            treeUri = treeUri,
            records = records,
            preferWhatsApp = false,
            chooserTitle = "Share Design"
        )
    }

    private fun prepareStandardShare(
        treeUri: Uri,
        records: List<DesignRecord>,
        preferWhatsApp: Boolean,
        chooserTitle: String
    ): PreparedShare? {
        val files = collectPhotoUris(treeUri, records)
        if (files.isEmpty()) return null

        val caption = buildCaption(records)
        val shareDir = prepareShareDir()
        val contentUris = ArrayList<Uri>()
        for ((index, pair) in files.withIndex()) {
            val (code, filename, sourceUri) = pair
            val outFile = File(shareDir, "${index + 1}_${code}_$filename")
            val copied = runCatching {
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }
                outFile.exists() && outFile.length() > 0
            }.getOrDefault(false)
            if (copied) {
                contentUris.add(FileProvider.getUriForFile(context, authority(), outFile))
            }
        }

        if (contentUris.isEmpty()) return null

        val baseIntent = buildShareIntent(contentUris, "image/*", caption)
        val launchIntent = if (preferWhatsApp) {
            val waPkg = findInstalledPackage(listOf("com.whatsapp", "com.whatsapp.w4b"))
            if (waPkg != null && canResolve(Intent(baseIntent).setPackage(waPkg))) {
                Intent(baseIntent).setPackage(waPkg)
            } else {
                createGrantingChooser(baseIntent, chooserTitle, contentUris)
            }
        } else {
            createGrantingChooser(baseIntent, chooserTitle, contentUris)
        }

        return PreparedShare(
            intent = launchIntent,
            caption = caption,
            toastMessage = if (preferWhatsApp) null else null
        )
    }

    fun prepareInstagramShare(treeUri: Uri, records: List<DesignRecord>): PreparedShare? {
        val files = collectPhotoUris(treeUri, records)
        if (files.isEmpty()) return null

        val caption = buildCaption(records)
        val shareDir = prepareShareDir()
        val contentUris = ArrayList<Uri>()
        for ((index, pair) in files.withIndex()) {
            val (code, filename, sourceUri) = pair
            val baseName = filename.substringBeforeLast('.')
            val outFile = File(shareDir, "${index + 1}_${code}_${baseName}.jpg")
            if (imageProcessor.normalizeToJpegFile(sourceUri, outFile)) {
                contentUris.add(FileProvider.getUriForFile(context, authority(), outFile))
            }
        }

        if (contentUris.isEmpty()) return null

        val igPkg = findInstalledPackage(listOf("com.instagram.android", "com.instagram.lite"))
        val multiIntent = buildShareIntent(contentUris, "image/jpeg", caption)
        val singleIntent = buildShareIntent(arrayListOf(contentUris[0]), "image/jpeg", caption)

        val launchIntent = when {
            igPkg != null && contentUris.size == 1 && canResolve(Intent(singleIntent).setPackage(igPkg)) -> {
                Intent(singleIntent).setPackage(igPkg)
            }
            igPkg != null && contentUris.size > 1 && canResolve(Intent(multiIntent).setPackage(igPkg)) -> {
                Intent(multiIntent).setPackage(igPkg)
            }
            igPkg != null && contentUris.size > 1 && canResolve(Intent(singleIntent).setPackage(igPkg)) -> {
                // Instagram Lite only accepts single-image ACTION_SEND; open with primary completed photo
                Intent(singleIntent).setPackage(igPkg)
            }
            else -> {
                val fallbackIntent = buildShareIntent(contentUris, "image/*", caption)
                createGrantingChooser(fallbackIntent, "Share to Instagram", contentUris)
            }
        }

        return PreparedShare(
            intent = launchIntent,
            caption = caption,
            toastMessage = "Caption copied — paste in Instagram"
        )
    }

    private fun buildShareIntent(uris: ArrayList<Uri>, mimeType: String, caption: String): Intent {
        val clip = buildClipData(uris)
        return if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uris[0])
                putExtra(Intent.EXTRA_TEXT, caption)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_TEXT, caption)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    private fun createGrantingChooser(target: Intent, title: String, uris: List<Uri>): Intent {
        return Intent.createChooser(target, title).apply {
            clipData = buildClipData(uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun buildClipData(uris: List<Uri>): ClipData {
        val clip = ClipData.newRawUri("Embroidery Photo", uris[0])
        for (i in 1 until uris.size) {
            clip.addItem(ClipData.Item(uris[i]))
        }
        return clip
    }

    private fun canResolve(intent: Intent): Boolean {
        val pm = context.packageManager
        val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return list.isNotEmpty()
    }

    private fun collectPhotoUris(treeUri: Uri, records: List<DesignRecord>): List<Triple<String, String, Uri>> {
        val result = mutableListOf<Triple<String, String, Uri>>()
        val maxPerDesign = if (records.size == 1) 10 else 1
        for (record in records) {
            val filenames = (record.completedFiles + listOfNotNull(record.referenceFile)).take(maxPerDesign)
            for (fname in filenames) {
                val uri = storage.resolveDesignFileUri(treeUri, record.code, fname)
                if (uri != null) {
                    result.add(Triple(record.code, fname, uri))
                }
            }
        }
        return result
    }

    private fun prepareShareDir(): File {
        return File(context.cacheDir, "share_temp").apply {
            deleteRecursively()
            mkdirs()
        }
    }

    private fun findInstalledPackage(candidates: List<String>): String? {
        val pm = context.packageManager
        for (pkg in candidates) {
            val installed = runCatching {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
            }.isSuccess
            if (installed) return pkg
        }
        return null
    }
}
