package com.chintu.embroidery.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.chintu.embroidery.ui.theme.LocalStudioPalette

@Composable
fun SocialScreen() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "Social Section",
            color = LocalStudioPalette.current.text,
            fontSize = 20.sp
        )
    }
}
