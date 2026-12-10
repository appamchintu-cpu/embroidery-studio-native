package com.chintu.embroidery

import com.chintu.embroidery.data.model.DesignRecord
import com.chintu.embroidery.data.model.DesignUtils
import com.chintu.embroidery.data.model.SortOrder
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class DesignUtilsTest {

    @Test
    fun sanitizeCode_uppercasesAndReplacesIllegalChars() {
        assertEquals("JC001", DesignUtils.sanitizeCode("  jc001 "))
        assertEquals("JC-001-A", DesignUtils.sanitizeCode("jc/001:a"))
        assertEquals("A-B", DesignUtils.sanitizeCode("a..b"))
    }

    @Test
    fun filterAndSort_tieBreaksByCodeDeterministically() {
        val r1 = DesignRecord(code = "JC002", name = "Peacock", categories = listOf("Bridal"), updatedAt = "2026-12-01T10:00:00Z")
        val r2 = DesignRecord(code = "JC001", name = "Lotus", categories = listOf("Bridal", "Blouse"), updatedAt = "2026-12-01T10:00:00Z")
        val r3 = DesignRecord(code = "AB009", name = "Border", categories = listOf("Saree"), updatedAt = "2026-12-02T10:00:00Z")

        val newest = DesignUtils.filterAndSort(listOf(r1, r2, r3), "All", "", SortOrder.NEWEST)
        assertEquals(listOf("AB009", "JC001", "JC002"), newest.map { it.code })

        val oldest = DesignUtils.filterAndSort(listOf(r1, r2, r3), "All", "", SortOrder.OLDEST)
        assertEquals(listOf("JC001", "JC002", "AB009"), oldest.map { it.code })

        val searched = DesignUtils.filterAndSort(listOf(r1, r2, r3), "Bridal", "lotus", SortOrder.NEWEST)
        assertEquals(listOf("JC001"), searched.map { it.code })
    }

    @Test
    fun jsonRoundTrip_preservesPwaSchema() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val original = DesignRecord(
            code = "JC001",
            name = "Floral",
            categories = listOf("Bridal"),
            notes = "Zari",
            referenceFile = "original-reference.jpg",
            completedFiles = listOf("completed-1.jpg"),
            thumbnailFile = "thumbnail.webp",
            createdAt = "2026-12-01T00:00:00Z",
            updatedAt = "2026-12-01T00:00:00Z"
        )
        val decoded = json.decodeFromString<DesignRecord>(json.encodeToString(original))
        assertEquals(original, decoded)
    }
}
