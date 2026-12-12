package com.chintu.embroidery.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.chintu.embroidery.data.model.DesignRecord
import com.chintu.embroidery.data.model.DesignUtils
import com.chintu.embroidery.data.model.PhotoItem
import com.chintu.embroidery.ui.components.InstagramIcon
import com.chintu.embroidery.ui.components.PhotoViewerDialog
import com.chintu.embroidery.ui.components.ViewerPhoto
import com.chintu.embroidery.ui.theme.LocalStudioPalette
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun DetailScreen(
    designs: List<DesignRecord>,
    currentCode: String,
    loadPhotosForDetail: suspend (DesignRecord) -> Pair<List<PhotoItem>, List<PhotoItem>>,
    onPageCodeChanged: (String) -> Unit,
    onBack: () -> Unit,
    onShareInstagram: (DesignRecord) -> Unit,
    onShareGeneral: (DesignRecord) -> Unit,
    onExportSingleZip: (DesignRecord) -> Unit,
    onEdit: (DesignRecord) -> Unit,
    onDelete: (DesignRecord) -> Unit
) {
    val p = LocalStudioPalette.current

    if (designs.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Design not found.", color = p.muted)
        }
        return
    }

    // Keep the opened design as the feed start while scrolling updates the active toolbar design.
    val startCode = remember { currentCode }
    val feed = remember(designs, startCode) {
        val start = designs.indexOfFirst { it.code == startCode }.coerceAtLeast(0)
        designs.drop(start)
    }
    val listState = rememberLazyListState()
    var visibleCode by remember(startCode) { mutableStateOf(startCode) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var viewerPhotos by remember { mutableStateOf<List<ViewerPhoto>>(emptyList()) }
    var viewerInitialIndex by remember { mutableIntStateOf(0) }
    val activeRecord = designs.firstOrNull { it.code == visibleCode } ?: feed.first()

    LaunchedEffect(listState, feed) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { index ->
                feed.getOrNull(index)?.let {
                    visibleCode = it.code
                    onPageCodeChanged(it.code)
                }
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ActionIconChip(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = p.text, modifier = Modifier.size(18.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ActionIconChip(onClick = { onShareInstagram(activeRecord) }) {
                    InstagramIcon(tint = p.text, modifier = Modifier.size(18.dp))
                }
                ActionIconChip(onClick = { onShareGeneral(activeRecord) }) {
                    Icon(Icons.Default.Share, contentDescription = "Share", tint = p.text, modifier = Modifier.size(18.dp))
                }
                ActionIconChip(onClick = { onExportSingleZip(activeRecord) }) {
                    Icon(Icons.Default.Download, contentDescription = "Export ZIP", tint = p.text, modifier = Modifier.size(18.dp))
                }
                ActionIconChip(onClick = { onEdit(activeRecord) }) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = p.text, modifier = Modifier.size(18.dp))
                }
                ActionIconChip(onClick = { showDeleteConfirm = true }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = p.danger, modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(feed, key = { it.code }) { record ->
                DetailPageContent(
                    record = record,
                    loadPhotosForDetail = loadPhotosForDetail,
                    onOpenPhotoGallery = { allPhotos, clickedIndex ->
                        viewerPhotos = allPhotos
                        viewerInitialIndex = clickedIndex
                    }
                )
            }
        }
    }

    if (viewerPhotos.isNotEmpty()) {
        PhotoViewerDialog(
            photos = viewerPhotos,
            initialIndex = viewerInitialIndex,
            onDismiss = { viewerPhotos = emptyList() }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = p.surface,
            titleContentColor = p.text,
            textContentColor = p.text,
            title = { Text("Delete ${activeRecord.code}?") },
            text = { Text("Delete design \"${activeRecord.code}\" and all its photos from your folder? This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(activeRecord)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = p.danger)
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = p.muted)
                }
            }
        )
    }
}

@Composable
private fun ActionIconChip(onClick: () -> Unit, content: @Composable () -> Unit) {
    val p = LocalStudioPalette.current
    Surface(
        shape = CircleShape,
        color = p.surface,
        border = BorderStroke(1.dp, p.border),
        modifier = Modifier.size(36.dp)
    ) {
        IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailPageContent(
    record: DesignRecord,
    loadPhotosForDetail: suspend (DesignRecord) -> Pair<List<PhotoItem>, List<PhotoItem>>,
    onOpenPhotoGallery: (allPhotos: List<ViewerPhoto>, index: Int) -> Unit
) {
    val p = LocalStudioPalette.current
    var refPhotos by remember(record.code, record.updatedAt) { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var compPhotos by remember(record.code, record.updatedAt) { mutableStateOf<List<PhotoItem>>(emptyList()) }

    LaunchedEffect(record.code, record.updatedAt) {
        val (refs, comps) = loadPhotosForDetail(record)
        refPhotos = refs
        compPhotos = comps
    }

    val allViewerPhotos = remember(record.code, refPhotos, compPhotos) {
        buildList {
            for (item in refPhotos) {
                add(ViewerPhoto(item.uriString, "${record.code} • Reference (${item.filename})"))
            }
            compPhotos.forEachIndexed { idx, item ->
                add(ViewerPhoto(item.uriString, "${record.code} • Completed ${idx + 1} (${item.filename})"))
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = p.surface,
            border = BorderStroke(1.dp, p.border),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(record.code, color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (record.name.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(record.name, color = p.muted, fontSize = 15.sp)
                }
                if (record.categories.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (cat in record.categories) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(p.primarySoft)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(cat, color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                if (record.notes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(record.notes, color = p.text, fontSize = 14.sp)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Created: ${DesignUtils.formatDateShort(record.createdAt)} | Updated: ${DesignUtils.formatDateShort(record.updatedAt)}",
                    color = p.muted,
                    fontSize = 12.sp
                )
            }
        }

        if (refPhotos.isNotEmpty()) {
            PhotoGroupSection(
                title = "Supplier / Reference Photo",
                code = record.code,
                photos = refPhotos,
                startIndex = 0,
                onOpenPhoto = { idx -> onOpenPhotoGallery(allViewerPhotos, idx) }
            )
        }

        if (compPhotos.isNotEmpty()) {
            PhotoGroupSection(
                title = "Completed Embroidery Photos",
                code = record.code,
                photos = compPhotos,
                startIndex = refPhotos.size,
                onOpenPhoto = { idx -> onOpenPhotoGallery(allViewerPhotos, idx) }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun PhotoGroupSection(
    title: String,
    code: String,
    photos: List<PhotoItem>,
    startIndex: Int,
    onOpenPhoto: (index: Int) -> Unit
) {
    val p = LocalStudioPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        photos.forEachIndexed { localIndex, item ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = p.surface,
                border = BorderStroke(1.dp, p.border),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onOpenPhoto(startIndex + localIndex) }
            ) {
                Column {
                    AsyncImage(
                        model = item.uriString,
                        contentDescription = "$code - ${item.filename}",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 460.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(p.border)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(item.filename, color = p.muted, fontSize = 12.sp)
                        Text(DesignUtils.formatBytes(item.sizeBytes), color = p.muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
