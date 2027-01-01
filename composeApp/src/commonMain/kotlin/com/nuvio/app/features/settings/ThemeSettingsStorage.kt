package com.nuvio.app.features.settings

import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.serialization.json.JsonObject

internal expect object ThemeSettingsStorage {
    fun loadSelectedTheme(profileId: Int = ProfileRepository.activeProfileId): String?
    fun saveSelectedTheme(themeName: String)
    fun loadCustomThemeColors(profileId: Int = ProfileRepository.activeProfileId): String?
    fun saveCustomThemeColors(colors: String)
    fun loadAmoledEnabled(): Boolean?
    fun saveAmoledEnabled(enabled: Boolean)
    fun loadGradientBackgroundEnabled(): Boolean?
    fun saveGradientBackgroundEnabled(enabled: Boolean)
    fun loadGradientLook(): String?
    fun saveGradientLook(value: String)
    fun loadLiquidGlassNativeTabBarEnabled(): Boolean?
    fun saveLiquidGlassNativeTabBarEnabled(enabled: Boolean)
    fun loadSelectedAppLanguage(): String?
    fun saveSelectedAppLanguage(languageCode: String)
    fun applySelectedAppLanguage(languageCode: String)
    fun loadMenuLayout(): String?
    fun saveMenuLayout(layout: String)
    fun loadNavBarStyle(): String?
    fun saveNavBarStyle(styleKey: String)
    fun loadNavBarGlowEnabled(): Boolean?
    fun saveNavBarGlowEnabled(enabled: Boolean)
    fun exportToSyncPayload(): JsonObject
    fun replaceFromSyncPayload(payload: JsonObject)
}
