package com.chintu.embroidery.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chintu.embroidery.data.model.DesignRecord
import com.chintu.embroidery.data.model.SortOrder
import com.chintu.embroidery.ui.components.DesignCard
import com.chintu.embroidery.ui.theme.LocalStudioPalette

@Composable
fun BrowseScreen(
    designs: List<DesignRecord>,
    allCategories: List<String>,
    thumbnailMap: Map<String, String>,
    activeCategory: String,
    searchQuery: String,
    sortOrder: SortOrder,
    selectedCodes: Set<String>,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectSort: (SortOrder) -> Unit,
    onLongPressCard: (String) -> Unit,
    onTapCard: (String) -> Unit,
    onClearSelection: () -> Unit,
    onShareInstagramSelected: () -> Unit,
    onShareWhatsAppSelected: () -> Unit
) {
    val p = LocalStudioPalette.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val columns = when {
        screenWidthDp >= 900 -> 4
        screenWidthDp >= 640 -> 3
        else -> 2
    }
    val inSelectMode = selectedCodes.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text("Search design code (e.g. JC001)...", color = p.muted, fontSize = 14.sp)
            },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = p.muted)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search", tint = p.muted)
                    }
                }
            },
            singleLine = true,
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = p.surface,
                unfocusedContainerColor = p.surface,
                focusedBorderColor = p.primary,
                unfocusedBorderColor = p.border,
                focusedTextColor = p.text,
                unfocusedTextColor = p.text
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (inSelectMode) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = p.surface,
                border = BorderStroke(1.dp, p.primary),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedCodes.size} selected",
                        color = p.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onClearSelection,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("Clear", color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onShareInstagramSelected,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, p.border),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("Instagram", color = p.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = onShareWhatsAppSelected,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = p.primary,
                                contentColor = p.primaryText
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val chips = listOf("All") + allCategories
            for (cat in chips) {
                val selected = activeCategory == cat
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) p.primary else p.surface)
                        .clickable { onSelectCategory(cat) }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = cat,
                        color = if (selected) p.primaryText else p.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${designs.size} design${if (designs.size == 1) "" else "s"}",
                color = p.muted,
                fontSize = 13.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SortChip(
                    label = "Newest",
                    active = sortOrder == SortOrder.NEWEST,
                    onClick = { onSelectSort(SortOrder.NEWEST) }
                )
                SortChip(
                    label = "Oldest",
                    active = sortOrder == SortOrder.OLDEST,
                    onClick = { onSelectSort(SortOrder.OLDEST) }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (designs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("No designs found.", color = p.muted, fontSize = 15.sp)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(designs, key = { it.code }) { record ->
                    DesignCard(
                        record = record,
                        thumbnailUri = thumbnailMap[record.code],
                        inSelectMode = inSelectMode,
                        isSelected = selectedCodes.contains(record.code),
                        onClick = { onTapCard(record.code) },
                        onLongClick = { onLongPressCard(record.code) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SortChip(label: String, active: Boolean, onClick: () -> Unit) {
    val p = LocalStudioPalette.current
    Surface(
        shape = CircleShape,
        color = if (active) p.primary else p.surface,
        border = BorderStroke(1.dp, if (active) p.primary else p.border),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (active) p.primaryText else p.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
