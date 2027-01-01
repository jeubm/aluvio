package com.nuvio.tv.ui.screens.settings

import androidx.compose.runtime.Composable

/** Aluvio has no settings sharing: the row is shown as it is. */
@Composable
internal fun ChoiceRow(title: String, vararg keys: String, enabled: Boolean = true, row: @Composable () -> Unit) = row()
