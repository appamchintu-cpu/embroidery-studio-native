package com.chintu.embroidery.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.chintu.embroidery.data.model.DesignRecord
import com.chintu.embroidery.ui.theme.LocalStudioPalette
import java.io.File

@Composable
fun UploadEditScreen(
    editingRecord: DesignRecord?,
    existingCategories: List<String>,
    resolveExistingFileUri: suspend (code: String, filename: String) -> Uri?,
    onCancel: () -> Unit,
    onSave: (
        code: String,
        name: String,
        cat1: String,
        cat2: String,
        notes: String,
        newRefUri: Uri?,
        newCompUris: List<Uri>,
        removeCompNames: List<String>,
        removeExistingRef: Boolean
    ) -> Unit
) {
    val p = LocalStudioPalette.current
    val context = LocalContext.current
    val editKey = editingRecord?.code ?: "__new__"

    var code by rememberSaveable(editKey) { mutableStateOf(editingRecord?.code ?: "") }
    var name by rememberSaveable(editKey) { mutableStateOf(editingRecord?.name ?: "") }
    var cat1 by rememberSaveable(editKey) { mutableStateOf(editingRecord?.categories?.getOrNull(0) ?: "") }
    var cat2 by rememberSaveable(editKey) { mutableStateOf(editingRecord?.categories?.getOrNull(1) ?: "") }
    var notes by rememberSaveable(editKey) { mutableStateOf(editingRecord?.notes ?: "") }

    var pendingRefUriStr by rememberSaveable(editKey) { mutableStateOf<String?>(null) }
    var existingRefUri by remember(editKey) { mutableStateOf<Uri?>(null) }
    var removeExistingRef by rememberSaveable(editKey) { mutableStateOf(false) }

    var pendingCompUriStrs by rememberSaveable(editKey) { mutableStateOf<List<String>>(emptyList()) }
    val existingCompPairs = remember(editKey) { mutableStateListOf<Pair<String, Uri>>() }
    var removeCompNames by rememberSaveable(editKey) { mutableStateOf<List<String>>(emptyList()) }

    var pendingCameraUriStr by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraTargetIsRef by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(editingRecord) {
        existingRefUri = null
        existingCompPairs.clear()
        if (editingRecord != null) {
            editingRecord.referenceFile?.let { fname ->
                existingRefUri = resolveExistingFileUri(editingRecord.code, fname)
            }
            for (fname in editingRecord.completedFiles) {
                resolveExistingFileUri(editingRecord.code, fname)?.let { uri ->
                    existingCompPairs.add(fname to uri)
                }
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val uriStr = pendingCameraUriStr
        if (success && !uriStr.isNullOrBlank()) {
            if (cameraTargetIsRef) {
                pendingRefUriStr = uriStr
                removeExistingRef = false
            } else {
                pendingCompUriStrs = pendingCompUriStrs + uriStr
            }
        }
        pendingCameraUriStr = null
    }

    val refGalleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            pendingRefUriStr = uri.toString()
            removeExistingRef = false
        }
    }

    val compGalleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            pendingCompUriStrs = pendingCompUriStrs + uris.map { it.toString() }
        }
    }

    fun launchCamera(isRef: Boolean) {
        val dir = File(context.cacheDir, "camera_temp").apply { mkdirs() }
        val photoFile = File(dir, "cap_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
        cameraTargetIsRef = isRef
        pendingCameraUriStr = uri.toString()
        takePictureLauncher.launch(uri)
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = p.surface,
        unfocusedContainerColor = p.surface,
        disabledContainerColor = p.surfaceSubtle,
        focusedBorderColor = p.primary,
        unfocusedBorderColor = p.border,
        focusedTextColor = p.text,
        unfocusedTextColor = p.text,
        disabledTextColor = p.muted
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (editingRecord != null) "Edit ${editingRecord.code}" else "New Design",
                color = p.text,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onCancel) {
                Text("Cancel", color = p.muted, fontWeight = FontWeight.SemiBold)
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = p.surface,
            border = BorderStroke(1.dp, p.border),
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    enabled = editingRecord == null,
                    label = { Text("Design Code *") },
                    placeholder = { Text("e.g. JC001") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Design Name (optional)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = cat1,
                        onValueChange = { cat1 = it },
                        label = { Text("Category 1 *") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = cat2,
                        onValueChange = { cat2 = it },
                        label = { Text("Category 2") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (existingCategories.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (suggestion in existingCategories) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(p.primarySoft)
                                    .clickable {
                                        if (cat1.isBlank()) cat1 = suggestion
                                        else if (cat2.isBlank() && cat1 != suggestion) cat2 = suggestion
                                        else cat1 = suggestion
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(suggestion, color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    minLines = 2,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = p.surface,
            border = BorderStroke(1.dp, p.border),
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Supplier / Reference Photo", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { launchCamera(isRef = true) },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Camera", color = p.text)
                    }
                    OutlinedButton(
                        onClick = { refGalleryLauncher.launch("image/*") },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Gallery", color = p.text)
                    }
                }
                val pendingRefUri = pendingRefUriStr?.let { Uri.parse(it) }
                val displayRefUri = pendingRefUri ?: if (!removeExistingRef) existingRefUri else null
                if (displayRefUri != null) {
                    PreviewThumbItem(
                        uri = displayRefUri,
                        onRemove = {
                            if (pendingRefUriStr != null) pendingRefUriStr = null
                            else removeExistingRef = true
                        }
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = p.surface,
            border = BorderStroke(1.dp, p.border),
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Completed Embroidery Photos", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { launchCamera(isRef = false) },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Camera", color = p.text)
                    }
                    OutlinedButton(
                        onClick = { compGalleryLauncher.launch("image/*") },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Gallery (Multi)", color = p.text)
                    }
                }

                val visibleExisting = existingCompPairs.filter { it.first !in removeCompNames }
                if (visibleExisting.isNotEmpty() || pendingCompUriStrs.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for ((fname, uri) in visibleExisting) {
                            PreviewThumbItem(
                                uri = uri,
                                onRemove = { removeCompNames = removeCompNames + fname }
                            )
                        }
                        for (uriStr in pendingCompUriStrs) {
                            PreviewThumbItem(
                                uri = Uri.parse(uriStr),
                                onRemove = { pendingCompUriStrs = pendingCompUriStrs - uriStr }
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                onSave(
                    code,
                    name,
                    cat1,
                    cat2,
                    notes,
                    pendingRefUriStr?.let { Uri.parse(it) },
                    pendingCompUriStrs.map { Uri.parse(it) },
                    removeCompNames,
                    removeExistingRef
                )
            },
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = p.primary, contentColor = p.primaryText),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Save Design to Phone", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun PreviewThumbItem(uri: Uri, onRemove: () -> Unit) {
    val p = LocalStudioPalette.current
    Box(
        modifier = Modifier
            .size(78.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(p.surfaceSubtle)
    ) {
        AsyncImage(
            model = uri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(3.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color(0xD1262129))
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Remove photo",
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}
