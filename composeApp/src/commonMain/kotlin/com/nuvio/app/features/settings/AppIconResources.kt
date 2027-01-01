package com.nuvio.app.features.settings

import com.nuvio.app.core.ui.AppTheme
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

internal val AppIconOption.labelResource: StringResource
    get() = when (this) {
        AppIconOption.ORIGINAL -> Res.string.settings_appearance_app_icon_original
        AppIconOption.GOLD -> Res.string.settings_appearance_app_icon_gold
        AppIconOption.ARCTIC_BLUE -> Res.string.settings_appearance_app_icon_arctic_blue
        AppIconOption.EMERALD -> Res.string.settings_appearance_app_icon_emerald
        AppIconOption.ROSE_GOLD -> Res.string.settings_appearance_app_icon_rose_gold
        AppIconOption.COPPER -> Res.string.settings_appearance_app_icon_copper
        AppIconOption.GRAPHITE -> Res.string.settings_appearance_app_icon_graphite
        AppIconOption.JADE -> Res.string.settings_appearance_app_icon_jade
        AppIconOption.CRIMSON -> Res.string.settings_appearance_app_icon_crimson
        AppIconOption.OCEAN -> Res.string.settings_appearance_app_icon_ocean
        AppIconOption.VIOLET -> Res.string.settings_appearance_app_icon_violet
        AppIconOption.AMBER -> Res.string.settings_appearance_app_icon_amber
        AppIconOption.ROSE -> Res.string.settings_appearance_app_icon_rose
    }

internal val AppIconOption.previewResource: DrawableResource
    get() = when (this) {
        AppIconOption.ORIGINAL -> Res.drawable.app_icon_original
        AppIconOption.GOLD -> Res.drawable.app_icon_gold
        AppIconOption.ARCTIC_BLUE -> Res.drawable.app_icon_arctic_blue
        AppIconOption.EMERALD -> Res.drawable.app_icon_emerald
        AppIconOption.ROSE_GOLD -> Res.drawable.app_icon_rose_gold
        AppIconOption.COPPER -> Res.drawable.app_icon_copper
        AppIconOption.GRAPHITE -> Res.drawable.app_icon_graphite
        AppIconOption.JADE -> Res.drawable.app_icon_jade
        AppIconOption.CRIMSON -> Res.drawable.app_icon_crimson
        AppIconOption.OCEAN -> Res.drawable.app_icon_ocean
        AppIconOption.VIOLET -> Res.drawable.app_icon_violet
        AppIconOption.AMBER -> Res.drawable.app_icon_amber
        AppIconOption.ROSE -> Res.drawable.app_icon_rose
    }

internal val AppIconOption.wordmarkResource: DrawableResource
    get() = when (this) {
        AppIconOption.ORIGINAL -> Res.drawable.app_logo_wordmark_original
        AppIconOption.GOLD -> Res.drawable.app_logo_wordmark_gold
        AppIconOption.ARCTIC_BLUE -> Res.drawable.app_logo_wordmark_arctic_blue
        AppIconOption.EMERALD -> Res.drawable.app_logo_wordmark_emerald
        AppIconOption.ROSE_GOLD -> Res.drawable.app_logo_wordmark_rose_gold
        AppIconOption.COPPER -> Res.drawable.app_logo_wordmark_copper
        AppIconOption.GRAPHITE -> Res.drawable.app_logo_wordmark_graphite
        AppIconOption.JADE -> Res.drawable.app_logo_wordmark_original
        AppIconOption.CRIMSON -> Res.drawable.app_logo_wordmark_original
        AppIconOption.OCEAN -> Res.drawable.app_logo_wordmark_original
        AppIconOption.VIOLET -> Res.drawable.app_logo_wordmark_original
        AppIconOption.AMBER -> Res.drawable.app_logo_wordmark_original
        AppIconOption.ROSE -> Res.drawable.app_logo_wordmark_original
    }

internal fun AppTheme.wordmarkResource(fallback: AppIconOption): DrawableResource =
    when (this) {
        AppTheme.GOLD -> AppIconOption.GOLD.wordmarkResource
        AppTheme.JADE -> AppIconOption.EMERALD.wordmarkResource
        AppTheme.ROSE_GOLD -> AppIconOption.ROSE_GOLD.wordmarkResource
        AppTheme.ARCTIC_BLUE -> AppIconOption.ARCTIC_BLUE.wordmarkResource
        AppTheme.GRAPHITE -> AppIconOption.GRAPHITE.wordmarkResource
        else -> fallback.wordmarkResource
    }
