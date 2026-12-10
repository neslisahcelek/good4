package com.good4.campuscats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier

// Prototype: the cat camera is iOS-only for now; Android shows the unavailable state.
@Composable
actual fun CatCameraView(
    controller: CatCameraController,
    onDetection: (CatDetection?) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier
) {
    LaunchedEffect(Unit) { onUnavailable() }
}
