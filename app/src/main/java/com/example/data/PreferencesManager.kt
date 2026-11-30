package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import com.example.util.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.smartShopDataStore by preferencesDataStore(name = "smart_shop_prefs")

class PreferencesManager(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACTIVE_ROLE = stringPreferencesKey("active_role")
        val ACTIVE_SHOP_ID = stringPreferencesKey("active_shop_id")
        val ACTIVE_STAFF_NAME = stringPreferencesKey("active_staff_name")
    }

    val languageFlow: Flow<AppLanguage> = context.smartShopDataStore.data.map { prefs ->
        AppLanguage.entries.firstOrNull { it.name == prefs[Keys.LANGUAGE] } ?: AppLanguage.HINDI
    }

    val themeModeFlow: Flow<ThemeMode> = context.smartShopDataStore.data.map { prefs ->
        ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] } ?: ThemeMode.LIGHT
    }

    val activeRoleFlow: Flow<UserRole> = context.smartShopDataStore.data.map { prefs ->
        UserRole.entries.firstOrNull { it.name == prefs[Keys.ACTIVE_ROLE] } ?: UserRole.ADMIN
    }

    val activeShopIdFlow: Flow<String?> = context.smartShopDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_SHOP_ID]
    }

    val activeStaffNameFlow: Flow<String?> = context.smartShopDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_STAFF_NAME]
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.smartShopDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.smartShopDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setActiveRole(role: UserRole) {
        context.smartShopDataStore.edit { it[Keys.ACTIVE_ROLE] = role.name }
    }

    suspend fun setActiveShopId(shopId: String) {
        context.smartShopDataStore.edit { it[Keys.ACTIVE_SHOP_ID] = shopId }
    }

    suspend fun setActiveStaffName(name: String) {
        context.smartShopDataStore.edit { it[Keys.ACTIVE_STAFF_NAME] = name }
    }
}
