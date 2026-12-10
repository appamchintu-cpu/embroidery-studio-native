package com.chintu.embroidery.data.model

import kotlinx.serialization.Serializable

@Serializable
data class DesignRecord(
    val code: String,
    val name: String = "",
    val categories: List<String> = emptyList(),
    val notes: String = "",
    val referenceFile: String? = null,
    val completedFiles: List<String> = emptyList(),
    val thumbnailFile: String? = null,
    val socialPosted: Boolean = false,
    val socialPostedAt: String? = null,
    val createdAt: String = "",
    val updatedAt: String = ""
)

enum class SortOrder {
    NEWEST,
    OLDEST
}

data class ScanResult(
    val records: List<DesignRecord>,
    val skippedInvalidFolders: List<String>
)

data class ImportResult(
    val importedCount: Int,
    val skippedCount: Int,
    val skippedDetails: List<String>
)

data class PhotoItem(
    val filename: String,
    val uriString: String,
    val sizeBytes: Long
)

object DesignUtils {
    private val INVALID_CODE_CHARS = Regex("""[\\/:*?"<>|]""")
    private val MULTI_DOTS = Regex("""\.{2,}""")

    fun sanitizeCode(raw: String?): String {
        return (raw ?: "")
            .trim()
            .uppercase()
            .replace(INVALID_CODE_CHARS, "-")
            .replace(MULTI_DOTS, "-")
    }

    fun extractCategories(designs: List<DesignRecord>): List<String> {
        return designs
            .flatMap { it.categories }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    fun filterAndSort(
        designs: List<DesignRecord>,
        activeCategory: String,
        searchQuery: String,
        sortOrder: SortOrder
    ): List<DesignRecord> {
        val q = searchQuery.trim().lowercase()
        val filtered = designs.filter { record ->
            val matchesCat = activeCategory == "All" || record.categories.contains(activeCategory)
            val matchesQuery = q.isEmpty() ||
                record.code.lowercase().contains(q) ||
                record.name.lowercase().contains(q)
            matchesCat && matchesQuery
        }
        return filtered.sortedWith { a, b ->
            val da = a.updatedAt.ifBlank { a.createdAt }
            val db = b.updatedAt.ifBlank { b.createdAt }
            val dateDiff = when (sortOrder) {
                SortOrder.OLDEST -> da.compareTo(db)
                SortOrder.NEWEST -> db.compareTo(da)
            }
            if (dateDiff != 0) dateDiff else a.code.compareTo(b.code)
        }
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1048576L -> String.format("%.1f KB", bytes / 1024.0)
            else -> String.format("%.2f MB", bytes / 1048576.0)
        }
    }

    fun formatDateShort(iso: String?): String {
        if (iso.isNullOrBlank()) return "—"
        return iso.substringBefore("T").ifBlank { iso }
    }
}
