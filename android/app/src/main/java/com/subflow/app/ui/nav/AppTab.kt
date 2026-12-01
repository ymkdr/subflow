package com.subflow.app.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector

/** Bottom navigation destinations (batch 1, SF-B51). */
enum class AppTab(val label: String, val icon: ImageVector) {
    HOME("首页", Icons.Filled.Home),
    LIBRARY("媒体库", Icons.Filled.VideoLibrary),
    TASKS("任务", Icons.Filled.Download),
    SETTINGS("设置", Icons.Filled.Settings),
}
