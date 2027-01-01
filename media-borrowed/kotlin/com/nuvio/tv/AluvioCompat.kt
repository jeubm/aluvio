package com.nuvio.tv

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp

/** Extra start margin and side menu opener the media screens read; the reference app sets them for Live TV. */
val LocalForkPageInset = compositionLocalOf { 0.dp }
val LocalOpenSidebar = compositionLocalOf<() -> Unit> { {} }
