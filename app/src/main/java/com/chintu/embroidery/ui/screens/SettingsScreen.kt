package com.chintu.embroidery.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chintu.embroidery.ui.theme.LocalStudioPalette

@Composable
fun SettingsScreen(
    hasPermission: Boolean,
    statusBanner: String?,
    onClose: () -> Unit,
    onChangeFolder: () -> Unit,
    onRescan: () -> Unit,
    onExportAllZip: () -> Unit,
    onImportZip: () -> Unit
) {
    val p = LocalStudioPalette.current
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
            Text("Settings", color = p.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = onClose) {
                Text("Close", color = p.muted, fontWeight = FontWeight.SemiBold)
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = p.surface,
            border = BorderStroke(1.dp, p.border),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Folder", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "Connect a different folder or rescan your current one.",
                    color = p.muted,
                    fontSize = 13.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onChangeFolder,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, p.border)
                    ) {
                        Text("Change Folder", color = p.text)
                    }
                    OutlinedButton(
                        onClick = onRescan,
                        enabled = hasPermission,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, p.border)
                    ) {
                        Text("Rescan", color = if (hasPermission) p.text else p.muted)
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = p.surface,
            border = BorderStroke(1.dp, p.border),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Backup & Restore", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "Original photos are kept without compression.",
                    color = p.muted,
                    fontSize = 13.sp
                )
                Button(
                    onClick = onExportAllZip,
                    enabled = hasPermission,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary, contentColor = p.primaryText),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text("Export Full Catalog ZIP", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onImportZip,
                    enabled = hasPermission,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text("Select Backup ZIP File", color = if (hasPermission) p.text else p.muted)
                }
            }
        }

        if (!statusBanner.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = p.successBg,
                border = BorderStroke(1.dp, p.successBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = statusBanner,
                    color = p.successText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}
