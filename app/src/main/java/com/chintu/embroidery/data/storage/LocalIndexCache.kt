package com.chintu.embroidery.data.storage

import android.content.Context
import android.net.Uri
import com.chintu.embroidery.data.model.DesignRecord
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class LocalIndexCache(context: Context) {
    private val prefs = context.getSharedPreferences("embroidery_prefs", Context.MODE_PRIVATE)
    private val cacheFile = File(context.filesDir, "designs_cache.json")
    private val thumbsFile = File(context.filesDir, "thumbnails_cache.json")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun getThemeMode(): String = prefs.getString("embroidery_theme", "light") ?: "light"

    fun setThemeMode(mode: String) {
        prefs.edit().putString("embroidery_theme", mode).apply()
    }

    fun getRootTreeUri(): Uri? {
        val raw = prefs.getString("root_tree_uri", null) ?: return null
        return runCatching { Uri.parse(raw) }.getOrNull()
    }

    fun setRootTreeUri(uri: Uri?) {
        prefs.edit().apply {
            if (uri == null) remove("root_tree_uri") else putString("root_tree_uri", uri.toString())
        }.apply()
    }

    fun getRootFolderName(): String = prefs.getString("root_folder_name", "") ?: ""

    fun setRootFolderName(name: String) {
        prefs.edit().putString("root_folder_name", name).apply()
    }

    fun loadCachedDesigns(): List<DesignRecord> {
        if (!cacheFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<DesignRecord>>(cacheFile.readText())
        }.getOrDefault(emptyList())
    }

    fun saveCachedDesigns(records: List<DesignRecord>) {
        runCatching {
            cacheFile.writeText(json.encodeToString(records))
        }
    }

    fun loadCachedThumbnails(): Map<String, String> {
        if (!thumbsFile.exists()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, String>>(thumbsFile.readText())
        }.getOrDefault(emptyMap())
    }

    fun saveCachedThumbnails(thumbs: Map<String, String>) {
        runCatching {
            thumbsFile.writeText(json.encodeToString(thumbs))
        }
    }

    fun clearCache() {
        runCatching {
            if (cacheFile.exists()) cacheFile.delete()
            if (thumbsFile.exists()) thumbsFile.delete()
        }
    }
}
